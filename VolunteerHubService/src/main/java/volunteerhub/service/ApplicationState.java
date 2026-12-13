package volunteerhub.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import jakarta.transaction.UserTransaction;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import volunteerhub.domain.*;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;

// all domain objects are persisted in MySQL with JPA (same idea as ApplicationState in StudyBuddy):
// the maps keep the objects in memory for fast reading, they are loaded from the database at startup,
// and every change is also written to the database with em.merge / em.remove
// only one instance (@ApplicationScoped) shared by all resources with @Inject
// the rules that need all the objects are here (unique username, category exists etc),
// the rules on one object stay in the domain
// synchronized because several requests can come at the same time
// @Transactional on the class: every public method runs in a database transaction

@ApplicationScoped
@Transactional
public class ApplicationState {

    private Map<UUID, Organisation> organisations;
    private Map<UUID, Volunteer> volunteers;
    private Map<UUID, Administrator> administrators;
    private Map<UUID, Event> events;
    private Map<String, Category> categories;     // title in lower case -> category
    private Map<String, UUID> usernames;          // username in lower case -> id
    private Map<String, UUID> organisationNames;  // same for organisation names

    @PersistenceContext
    private EntityManager em;

    // used only at startup: @Transactional does not apply to @PostConstruct
    @Resource
    private UserTransaction utx;

    @PostConstruct
    public synchronized void init() {
        clearObjects();
        loadFromDatabase();
        if (usernames.isEmpty()) {   // empty database (first start): add the demo data
            try {
                utx.begin();
                DemoData.populate(this);
                BulkData.populate(this, Utils.hashPassword("password"));
                utx.commit();
            } catch (Exception e) {
                try {
                    utx.rollback();
                } catch (Exception ignored) {
                }
                throw new IllegalStateException("Could not save the demo data", e);
            }
        }
    }

    // /service/reset: empties the tables and adds the demo data again
    public synchronized void reset() {
        clearObjects();
        clearTables();
        DemoData.populate(this);
        BulkData.populate(this, Utils.hashPassword("password"));
    }

    private void clearObjects() {
        organisations = new LinkedHashMap<>();
        volunteers = new LinkedHashMap<>();
        administrators = new LinkedHashMap<>();
        events = new LinkedHashMap<>();
        categories = new LinkedHashMap<>();
        usernames = new HashMap<>();
        organisationNames = new HashMap<>();
    }

    private void clearTables() {
        em.createNativeQuery("SET FOREIGN_KEY_CHECKS = 0").executeUpdate();
        for (var table : List.of("SAVED_EVENT", "VOLUNTEER_CATEGORY", "EVENT", "VOLUNTEER", "ORGANISATION",
                "ADMINISTRATOR", "USER", "CATEGORY")) {
            em.createNativeQuery("DELETE FROM `" + table + "`").executeUpdate();
        }
        em.createNativeQuery("SET FOREIGN_KEY_CHECKS = 1").executeUpdate();
        em.getEntityManagerFactory().getCache().evictAll();   // JPA must forget the deleted objects
    }

    // reads every table and rebuilds the maps
    private void loadFromDatabase() {
        for (var category : em.createQuery("SELECT c FROM Category c", Category.class).getResultList()) {
            categories.put(key(category.getTitle()), category);
        }
        for (var admin : em.createQuery("SELECT a FROM Administrator a", Administrator.class).getResultList()) {
            administrators.put(admin.getUUID(), admin);
            usernames.put(key(admin.getUsername()), admin.getUUID());
        }
        for (var org : em.createQuery("SELECT o FROM Organisation o", Organisation.class).getResultList()) {
            org.setEvents(null);
            organisations.put(org.getUUID(), org);
            usernames.put(key(org.getUsername()), org.getUUID());
            organisationNames.put(key(org.getOrganisationName()), org.getUUID());
        }
        // the list of events of an organisation is not a column: we rebuild it with EVENT.ORGANISATIONID
        for (var event : em.createQuery("SELECT e FROM Event e ORDER BY e.startDate", Event.class).getResultList()) {
            var owner = organisations.get(event.getOrganisationId());
            if (owner != null) {
                var status = event.getStatus();
                owner.addEvent(event);          // addEvent sets PENDING, so we put the real status back
                event.setStatus(status);
                event.setCategory(categories.get(key(event.getCategory().getTitle())));
                events.put(event.getEventId(), event);
            }
        }
        for (var volunteer : em.createQuery("SELECT v FROM Volunteer v", Volunteer.class).getResultList()) {
            // use the same objects as in the maps, so a change of an event is seen everywhere
            volunteer.setPreferredCategories(volunteer.getPreferredCategories().stream()
                    .map(c -> categories.get(key(c.getTitle()))).filter(Objects::nonNull).toList());
            volunteer.setSavedEvents(volunteer.getSavedEvents().stream()
                    .map(e -> events.get(e.getEventId())).filter(Objects::nonNull).toList());
            volunteers.put(volunteer.getUUID(), volunteer);
            usernames.put(key(volunteer.getUsername()), volunteer.getUUID());
        }
    }

    public synchronized List<Category> getCategories() {
        return new ArrayList<>(categories.values());
    }

    public synchronized Category addCategory(Category category) {
        if (category == null || isBlank(category.getTitle())) {
            throw new IllegalArgumentException("A category must have a title");
        }
        if (categories.containsKey(key(category.getTitle()))) {
            throw conflict("The category '" + category.getTitle() + "' already exists");
        }
        var newCategory = new Category(category.getTitle().trim(), category.getDescription());
        em.persist(newCategory);
        categories.put(key(newCategory.getTitle()), newCategory);
        return newCategory;
    }

    // only for DemoData
    Category ensureDemoCategory(Category category) {
        var existing = categories.get(key(category.getTitle()));
        if (existing != null) {
            return existing;
        }
        em.persist(category);
        categories.put(key(category.getTitle()), category);
        return category;
    }

    // takes the category from our list so "music" and "Music " are the same, 400 if unknown
    private Category officialCategory(Category category) {
        if (category == null || isBlank(category.getTitle())) {
            throw new IllegalArgumentException("A category is required");
        }
        var official = categories.get(key(category.getTitle()));
        if (official == null) {
            throw new IllegalArgumentException("Unknown category '" + category.getTitle() + "'. Available: "
                    + categories.values().stream().map(Category::getTitle).toList());
        }
        return official;
    }

    // checks for every new account: unique username, password hashed with BCrypt, status ACTIVE
    private void registerUser(User user) {
        registerUser(user, true);
    }

    // hashPassword = false only for BulkData: its password is already hashed once for all
    // (hashing 2000 passwords with BCrypt would take minutes)
    private void registerUser(User user, boolean hashPassword) {
        if (user == null) {
            throw new IllegalArgumentException("The request body is empty");
        }
        if (isBlank(user.getUsername())) {
            throw new IllegalArgumentException("A username is required");
        }
        if (isBlank(user.getPassword())) {
            throw new IllegalArgumentException("A password is required");
        }
        checkProfile(user);
        if (usernames.containsKey(key(user.getUsername()))) {
            throw conflict("The username '" + user.getUsername() + "' is already taken");
        }
        var id = user.getUUID() != null ? user.getUUID() : UUID.randomUUID();
        if (findUser(id) != null) {
            throw conflict("A user with id " + id + " already exists");
        }
        user.setUUID(id);
        user.setStatus(AccountStatus.ACTIVE);
        if (hashPassword) {
            user.setPassword(Utils.hashPassword(user.getPassword()));
        }
        usernames.put(key(user.getUsername()), id);
    }

    // for a PUT: new username must be free, empty password = keep the old one
    private void prepareUserUpdate(User existing, User update) {
        if (update == null) {
            throw new IllegalArgumentException("The request body is empty");
        }
        if (isBlank(update.getUsername())) {
            throw new IllegalArgumentException("A username is required");
        }
        checkProfile(update);
        var owner = usernames.get(key(update.getUsername()));
        if (owner != null && !owner.equals(existing.getUUID())) {
            throw conflict("The username '" + update.getUsername() + "' is already taken");
        }
        var password = update.getPassword();
        if (isBlank(password) || password.equals(existing.getPassword())) {
            update.setPassword(null); // null -> replaceWith keeps the old password
        } else {
            update.setPassword(Utils.hashPassword(password));
        }
    }

    // first name, last name and email are mandatory
    private static void checkProfile(User user) {
        if (isBlank(user.getFirstName()) || isBlank(user.getLastName())) {
            throw new IllegalArgumentException("A first name and a last name are required");
        }
        if (isBlank(user.getEmail()) || !user.getEmail().contains("@")) {
            throw new IllegalArgumentException("A valid email address is required");
        }
    }

    private void renameUser(User existing, String oldUsername) {
        usernames.remove(key(oldUsername));
        usernames.put(key(existing.getUsername()), existing.getUUID());
    }

    private User findUser(UUID id) {
        if (organisations.containsKey(id)) return organisations.get(id);
        if (volunteers.containsKey(id)) return volunteers.get(id);
        return administrators.get(id);
    }

    public synchronized LoginResult authenticate(String username, String password) {
        var id = username == null ? null : usernames.get(key(username));
        var user = id == null ? null : findUser(id);
        if (user == null || password == null || !Utils.checkPassword(password, user.getPassword())) {
            throw new NotAuthorizedException("Wrong username or password", "Basic");
        }
        if (user.getStatus() == AccountStatus.SUSPENDED) {
            throw new ForbiddenException("This account is suspended");
        }
        return new LoginResult(user.getUUID(), user.getClass().getSimpleName().toUpperCase(), user.getFullName());
    }

    public synchronized List<Volunteer> getAllVolunteers() {
        return new ArrayList<>(volunteers.values());
    }

    public synchronized Volunteer getVolunteer(UUID id) {
        return orNotFound(volunteers.get(id), "volunteer", id);
    }

    public synchronized Volunteer addVolunteer(Volunteer volunteer) {
        return addVolunteer(volunteer, true);
    }

    // only for BulkData
    Volunteer importVolunteer(Volunteer volunteer) {
        return addVolunteer(volunteer, false);
    }

    private Volunteer addVolunteer(Volunteer volunteer, boolean hashPassword) {
        registerUser(volunteer, hashPassword);
        volunteer.setPreferredCategories(officialCategories(volunteer.getPreferredCategories()));
        volunteer.setSavedEvents(null); // saved events only with the save action
        volunteers.put(volunteer.getUUID(), volunteer);
        em.merge(volunteer);
        return volunteer;
    }

    public synchronized Volunteer updateVolunteer(UUID id, Volunteer update) {
        var volunteer = getVolunteer(id);
        prepareUserUpdate(volunteer, update);
        update.setPreferredCategories(officialCategories(update.getPreferredCategories()));
        var oldUsername = volunteer.getUsername();
        volunteer.replaceWith(update);
        renameUser(volunteer, oldUsername);
        em.merge(volunteer);
        return volunteer;
    }

    public synchronized void removeVolunteer(UUID id) {
        var volunteer = getVolunteer(id);
        removeFromDatabase(Volunteer.class, id);
        volunteers.remove(id);
        usernames.remove(key(volunteer.getUsername()));
    }

    public synchronized Volunteer saveEvent(UUID volunteerId, UUID eventId) {
        var volunteer = getVolunteer(volunteerId);
        var event = getEvent(eventId);
        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw conflict("Only a published event can be saved, but its status is " + event.getStatus());
        }
        volunteer.saveEvent(event);
        em.merge(volunteer);
        return volunteer;
    }

    public synchronized Volunteer removeSavedEvent(UUID volunteerId, UUID eventId) {
        var volunteer = getVolunteer(volunteerId);
        volunteer.removeSavedEvent(getEvent(eventId));
        em.merge(volunteer);
        return volunteer;
    }

    // published events that match the preferences, if a preference is empty we don't filter on it
    public synchronized List<Event> recommendationsFor(UUID volunteerId) {
        var volunteer = getVolunteer(volunteerId);
        var preferred = volunteer.getPreferredCategories();
        var city = volunteer.getPreferredLocation();
        var from = volunteer.getAvailableFrom();
        var to = volunteer.getAvailableTo();
        if (preferred.isEmpty() && isBlank(city)) {
            return List.of();   // no preferences yet -> nothing to recommend
        }
        return publishedEvents()
                .filter(e -> preferred.isEmpty() || preferred.contains(e.getCategory()))
                .filter(e -> isBlank(city) || cityOf(e).equalsIgnoreCase(city.trim()))
                .filter(e -> from == null || to == null || e.overlaps(from, to))
                .filter(e -> !volunteer.getSavedEvents().contains(e))
                .sorted(Comparator.comparing(Event::getStartDate))
                .toList();
    }

    private List<Category> officialCategories(List<Category> list) {
        return list.stream().map(this::officialCategory).toList();
    }

    public synchronized List<Organisation> getAllOrganisations() {
        return new ArrayList<>(organisations.values());
    }

    public synchronized Organisation getOrganisation(UUID id) {
        return orNotFound(organisations.get(id), "organisation", id);
    }

    public synchronized Organisation addOrganisation(Organisation organisation) {
        return addOrganisation(organisation, true);
    }

    // only for BulkData
    Organisation importOrganisation(Organisation organisation) {
        return addOrganisation(organisation, false);
    }

    private Organisation addOrganisation(Organisation organisation, boolean hashPassword) {
        if (organisation == null || isBlank(organisation.getOrganisationName())) {
            throw new IllegalArgumentException("An organisation name is required");
        }
        if (isBlank(organisation.getWebsiteUrl())) {
            throw new IllegalArgumentException("The website URL of the organisation is required");
        }
        if (organisationNames.containsKey(key(organisation.getOrganisationName()))) {
            throw conflict("The organisation '" + organisation.getOrganisationName() + "' already exists");
        }
        registerUser(organisation, hashPassword);
        organisation.setEvents(null); // events are added with POST /events
        organisations.put(organisation.getUUID(), organisation);
        organisationNames.put(key(organisation.getOrganisationName()), organisation.getUUID());
        em.merge(organisation);
        return organisation;
    }

    public synchronized Organisation updateOrganisation(UUID id, Organisation update) {
        var organisation = getOrganisation(id);
        prepareUserUpdate(organisation, update);
        if (isBlank(update.getOrganisationName())) {
            throw new IllegalArgumentException("An organisation name is required");
        }
        var owner = organisationNames.get(key(update.getOrganisationName()));
        if (owner != null && !owner.equals(id)) {
            throw conflict("The organisation '" + update.getOrganisationName() + "' already exists");
        }
        var oldUsername = organisation.getUsername();
        var oldName = organisation.getOrganisationName();
        organisation.replaceWith(update);
        renameUser(organisation, oldUsername);
        organisationNames.remove(key(oldName));
        organisationNames.put(key(organisation.getOrganisationName()), id);
        em.merge(organisation);
        return organisation;
    }

    // deletes its events too
    public synchronized void removeOrganisation(UUID id) {
        var organisation = getOrganisation(id);
        organisation.getEvents().forEach(this::forgetEvent);
        removeFromDatabase(Organisation.class, id);
        organisations.remove(id);
        usernames.remove(key(organisation.getUsername()));
        organisationNames.remove(key(organisation.getOrganisationName()));
    }

    public synchronized List<Event> getEventsOf(UUID organisationId) {
        var organisation = getOrganisation(organisationId);
        organisation.getEvents().forEach(this::expireStoredEvent);
        return organisation.getEvents();
    }

    // every filter is optional, expired events are updated here
    public synchronized List<Event> getEvents(EventStatus status, String category, String city,
                                              LocalDate from, LocalDate to) {
        if ((from == null) != (to == null)) {
            throw new IllegalArgumentException("Use both 'from' and 'to' to filter by dates");
        }
        events.values().forEach(this::expireStoredEvent);
        return events.values().stream()
                .filter(e -> status == null || e.getStatus() == status)
                .filter(e -> isBlank(category) || e.getCategory().getTitle().equalsIgnoreCase(category.trim()))
                .filter(e -> isBlank(city) || cityOf(e).equalsIgnoreCase(city.trim()))
                .filter(e -> from == null || e.overlaps(from, to))
                .toList();
    }

    public synchronized Event getEvent(UUID id) {
        var event = orNotFound(events.get(id), "event", id);
        expireStoredEvent(event);
        return event;
    }

    private void expireStoredEvent(Event event) {
        var previous = event.getStatus();
        event.expireIfPast();
        if (event.getStatus() != previous) {
            storeEvent(event);
        }
    }

    // new event -> PENDING until an admin accepts it
    public synchronized Event addEvent(Event event) {
        checkEventData(event);
        if (event.getOrganisationId() == null) {
            throw new IllegalArgumentException("The organisationId of the event is required");
        }
        var organisation = getOrganisation(event.getOrganisationId());
        if (organisation.getStatus() == AccountStatus.SUSPENDED) {
            throw new ForbiddenException("A suspended organisation cannot post events");
        }
        if (event.getStartDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("A new event cannot start in the past");
        }
        event.setEventId(UUID.randomUUID());
        event.setCategory(officialCategory(event.getCategory()));
        event.setStatus(EventStatus.PENDING);
        organisation.addEvent(event);
        events.put(event.getEventId(), event);
        storeEvent(event);
        return event;
    }

    // after an edit the event goes back to PENDING
    public synchronized Event updateEvent(UUID id, Event update) {
        var event = getEvent(id);
        checkEventData(update);
        update.setCategory(officialCategory(update.getCategory()));
        ownerOf(event).editEvent(event, update);
        storeEvent(event);
        return event;
    }

    public synchronized void removeEvent(UUID id) {
        var event = getEvent(id);
        ownerOf(event).removeEvent(event);
        forgetEvent(event);
    }

    public synchronized Event closeRecruitment(UUID id) {
        var event = getEvent(id);
        ownerOf(event).closeRecruitment(event);
        storeEvent(event);
        return event;
    }

    private void checkEventData(Event event) {
        if (event == null) {
            throw new IllegalArgumentException("The request body is empty");
        }
        if (isBlank(event.getTitle())) {
            throw new IllegalArgumentException("A title is required");
        }
        if (event.getStartDate() == null || event.getEndDate() == null) {
            throw new IllegalArgumentException("A startDate and an endDate are required (format YYYY-MM-DD)");
        }
        if (event.getLocation() == null || isBlank(event.getLocation().getCity())) {
            throw new IllegalArgumentException("A location with at least a city is required");
        }
        if (event.getVolunteersNeeded() < 1) {
            throw new IllegalArgumentException("Volunteers needed must be above 0");
        }
        if (isBlank(event.getRecruitmentLink())) {
            throw new IllegalArgumentException("A recruitment link is required");
        }
    }

    private Organisation ownerOf(Event event) {
        return getOrganisation(event.getOrganisationId());
    }

    // removes the event everywhere, also from the saved events of the volunteers
    private void forgetEvent(Event event) {
        for (var volunteer : volunteers.values()) {
            if (volunteer.getSavedEvents().contains(event)) {
                volunteer.removeSavedEvent(event);
                em.merge(volunteer);
            }
        }
        em.flush();   // the rows in SAVED_EVENT must be gone before the event is deleted
        removeFromDatabase(Event.class, event.getEventId());
        events.remove(event.getEventId());
    }

    private Stream<Event> publishedEvents() {
        events.values().forEach(this::expireStoredEvent);
        return events.values().stream().filter(e -> e.getStatus() == EventStatus.PUBLISHED);
    }

    public synchronized List<Administrator> getAllAdministrators() {
        return new ArrayList<>(administrators.values());
    }

    public synchronized Administrator getAdministrator(UUID id) {
        return orNotFound(administrators.get(id), "administrator", id);
    }

    public synchronized Event acceptEvent(UUID adminId, UUID eventId) {
        var event = getEvent(eventId);
        getAdministrator(adminId).acceptEvent(event); // the domain checks that it's PENDING
        storeEvent(event);
        return event;
    }

    public synchronized Event refuseEvent(UUID adminId, UUID eventId) {
        var event = getEvent(eventId);
        getAdministrator(adminId).refuseEvent(event);
        storeEvent(event);
        return event;
    }

    public synchronized void removeEventAsAdmin(UUID adminId, UUID eventId) {
        var event = getEvent(eventId);
        getAdministrator(adminId).removeEvent(ownerOf(event), event);
        forgetEvent(event);
    }

    public synchronized User suspendAccount(UUID adminId, UUID userId) {
        var admin = getAdministrator(adminId);
        var user = getManagedUser(userId);
        admin.suspendAccount(user);
        em.merge(user);
        return user;
    }

    public synchronized User reactivateAccount(UUID adminId, UUID userId) {
        var admin = getAdministrator(adminId);
        var user = getManagedUser(userId);
        admin.reactivateAccount(user);
        em.merge(user);
        return user;
    }

    // needs all the users so it's here and not in the domain
    public synchronized void removeAccount(UUID adminId, UUID userId) {
        getAdministrator(adminId);
        var user = getManagedUser(userId);
        if (user instanceof Organisation) {
            removeOrganisation(userId);
        } else {
            removeVolunteer(userId);
        }
    }

    // an admin can't suspend or delete another admin
    private User getManagedUser(UUID userId) {
        if (administrators.containsKey(userId)) {
            throw new ForbiddenException("An administrator account cannot be managed through this action");
        }
        return orNotFound(findUser(userId), "user", userId);
    }

    // only for DemoData
    void addAdministrator(Administrator administrator) {
        registerUser(administrator);
        administrators.put(administrator.getUUID(), administrator);
        em.merge(administrator);
    }

    boolean isPublished(UUID eventId) {
        return events.containsKey(eventId) && getEvent(eventId).getStatus() == EventStatus.PUBLISHED;
    }

    private void storeEvent(Event event) {
        em.merge(event);
    }

    // finds the row in the database and deletes it
    private <T> void removeFromDatabase(Class<T> type, UUID id) {
        var managed = em.find(type, id);
        if (managed != null) {
            em.remove(managed);
        }
    }

    // only for DemoData: fixed id and status, also past events
    void importEvent(Event event, EventStatus status) {
        checkEventData(event);
        event.setCategory(officialCategory(event.getCategory()));
        getOrganisation(event.getOrganisationId()).addEvent(event);
        event.setStatus(status);
        events.put(event.getEventId(), event);
        storeEvent(event);
    }

    private static String key(String text) {
        return text.trim().toLowerCase();
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static String cityOf(Event event) {
        return event.getLocation() == null || event.getLocation().getCity() == null ? "" : event.getLocation().getCity();
    }

    private static <T> T orNotFound(T object, String what, UUID id) {
        if (object == null) {
            throw new NotFoundException("No " + what + " with id " + id);
        }
        return object;
    }

    private static ClientErrorException conflict(String message) {
        return new ClientErrorException(message, Response.Status.CONFLICT);
    }
}