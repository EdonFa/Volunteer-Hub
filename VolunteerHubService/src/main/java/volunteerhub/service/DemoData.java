package volunteerhub.service;

import volunteerhub.domain.*;

import java.time.LocalDate;
import java.util.UUID;

// demo data loaded at startup and with /service/reset
// real Swiss festivals with their real volunteer pages, so the links in the demo actually work
// the contact people and their emails are made up, password is "password" for everyone
// fixed ids so the postman requests always work
final class DemoData {

    static final UUID ADMIN = id("a0001");
    static final UUID URBAINES = id("b0001");
    static final UUID ANTIGEL = id("b0002");
    static final UUID PRIX_DE_LAUSANNE = id("b0003");
    static final UUID BLACK_MOVIE = id("b0004");
    static final UUID CULLY_JAZZ = id("b0005");
    static final UUID IMAGES_VEVEY = id("b0006");
    static final UUID LEA = id("c0001");
    static final UUID TOM = id("c0002");
    static final UUID URBAINES_2026 = id("e0001");
    static final UUID ANTIGEL_2027 = id("e0002");
    static final UUID PRIX_2027 = id("e0003");
    static final UUID BLACK_MOVIE_2027 = id("e0004");
    static final UUID IMAGES_2026 = id("e0005");
    static final UUID CULLY_JAZZ_2027 = id("e0006");

    private static final String PASSWORD = "password";

    private DemoData() {
    }

    static void populate(ApplicationState state) {
        var today = LocalDate.now();

        // categories from the project description
        var music = state.ensureDemoCategory(new Category("Music", "Concerts, music festivals, and live performances."));
        var dance = state.ensureDemoCategory(new Category("Dance", "Dance shows, festivals, and workshops."));
        var theatre = state.ensureDemoCategory(new Category("Theatre", "Plays, street theatre, and stage productions."));
        var cinema = state.ensureDemoCategory(new Category("Cinema", "Film screenings, film festivals, and Q&A sessions."));
        var visualArts = state.ensureDemoCategory(new Category("Visual arts", "Exhibitions, museums, and art fairs."));

        state.addAdministrator(new Administrator(ADMIN, "Alex", "Moderator", "admin@volunteerhub.ch", "admin", PASSWORD));

        state.addOrganisation(new Organisation(URBAINES, "Marie", "Dupont", "marie.dupont@example.ch",
                "marie", PASSWORD, "Les Urbaines", null, "https://2026.urbaines.ch"));
        state.addOrganisation(new Organisation(ANTIGEL, "Karim", "Haddad", "karim.haddad@example.ch",
                "karim", PASSWORD, "Festival Antigel", null, "https://antigel.ch"));
        state.addOrganisation(new Organisation(PRIX_DE_LAUSANNE, "Sophie", "Rochat", "sophie.rochat@example.ch",
                "sophie", PASSWORD, "Prix de Lausanne", null, "https://www.prixdelausanne.org"));
        state.addOrganisation(new Organisation(BLACK_MOVIE, "Julie", "Favre", "julie.favre@example.ch",
                "julie", PASSWORD, "Black Movie", null, "https://blackmovie.ch"));
        state.addOrganisation(new Organisation(CULLY_JAZZ, "Nicolas", "Berset", "nicolas.berset@example.ch",
                "nicolas", PASSWORD, "Cully Jazz Festival", null, "https://cullyjazz.ch"));
        state.addOrganisation(new Organisation(IMAGES_VEVEY, "Anna", "Keller", "anna.keller@example.ch",
                "anna", PASSWORD, "Festival Images Vevey", null, "https://www.images.ch"));

        // happens in a few days, so the weather forecast shows up on its page
        state.importEvent(event(URBAINES_2026, URBAINES, "Les Urbaines 2026",
                "30th edition of the Lausanne festival of emerging performing arts. "
                        + "Help welcome the audience and run the venues during the festival weekend.",
                new Address("Rue de Genève 57", "1004", "Lausanne"),
                LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 6),
                theatre, 40, "https://2026.urbaines.ch"), EventStatus.PUBLISHED);

        state.importEvent(event(ANTIGEL_2027, ANTIGEL, "Festival Antigel 2027",
                "Music, dance and clubbing across the Geneva region. "
                        + "Missions at the bar, the ticket office, setup and welcoming the public.",
                new Address("Route du Bois-des-Frères 51A", "1219", "Vernier"),
                LocalDate.of(2027, 1, 28), LocalDate.of(2027, 2, 21),
                music, 80, "https://antigel.ch/benevoles/"), EventStatus.PUBLISHED);

        // waiting for the admin, good for the demo of accept / refuse
        state.importEvent(event(PRIX_2027, PRIX_DE_LAUSANNE, "Prix de Lausanne 2027",
                "International ballet competition for young dancers at Beaulieu. "
                        + "Volunteers help with access control and drive the guests.",
                new Address("Avenue des Bergières 10", "1004", "Lausanne"),
                LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 7),
                dance, 30, "https://www.prixdelausanne.org/job-offers/"), EventStatus.PENDING);

        // the organisation already has enough volunteers
        state.importEvent(event(BLACK_MOVIE_2027, BLACK_MOVIE, "Black Movie 2027",
                "International independent film festival in Geneva. "
                        + "Volunteers work on logistics, the bars and welcoming the audience.",
                new Address("Rue du Général-Dufour 16", "1204", "Genève"),
                LocalDate.of(2027, 1, 22), LocalDate.of(2027, 1, 31),
                cinema, 100, "https://blackmovie.ch/interedition/fr/le_festival/participer.php"), EventStatus.CLOSED);

        // already over, so it becomes EXPIRED
        state.importEvent(event(IMAGES_2026, IMAGES_VEVEY, "Biennale Images Vevey 2026",
                "10th edition of the photography biennale, with images all over the streets of Vevey. "
                        + "Help welcome visitors and guide them between the exhibitions.",
                new Address("Chemin du Verger 10", "1800", "Vevey"),
                LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 27),
                visualArts, 50, "https://www.images.ch/en/"), EventStatus.PUBLISHED);

        // their volunteer registrations are already closed on the real website
        state.importEvent(event(CULLY_JAZZ_2027, CULLY_JAZZ, "Cully Jazz Festival 2027",
                "44th edition of the jazz festival in the Lavaux village of Cully. "
                        + "Join the 700 volunteers: bars, kitchens, stages, ticketing and more.",
                new Address("Place de l'Hôtel-de-Ville 2", "1096", "Cully"),
                LocalDate.of(2027, 4, 2), LocalDate.of(2027, 4, 10),
                music, 700, "https://cullyjazz.ch/fr/benevoles"), EventStatus.CLOSED);

        state.restoreEvents();

        // Léa likes music and theatre, she already saved Les Urbaines
        // so Antigel is recommended to her
        var lea = new Volunteer(LEA, "Léa", "Martin", "lea.martin@mail.ch", "lea", PASSWORD,
                new Address("Avenue de Cour 10", "1007", "Lausanne"));
        lea.addPreferredCategory(music);
        lea.addPreferredCategory(theatre);
        lea.setAvailability(today, today.plusDays(180));
        state.addVolunteer(lea);
        if (state.isPublished(URBAINES_2026)) {
            state.saveEvent(LEA, URBAINES_2026);
        }

        // Tom likes dance in Lausanne: nothing for him until the admin accepts the Prix de Lausanne
        var tom = new Volunteer(TOM, "Tom", "Keller", "tom.keller@mail.ch", "tom", PASSWORD,
                new Address("Rue de Carouge 25", "1205", "Genève"));
        tom.setPreferredLocation("Lausanne");
        tom.addPreferredCategory(dance);
        state.addVolunteer(tom);
    }

    private static Event event(UUID id, UUID organisationId, String title, String description, Address location,
                               LocalDate start, LocalDate end, Category category, int needed, String link) {
        return new Event(id, organisationId, title, description, location, start, end, category, needed, link);
    }

    // id("e0001") -> 00000000-0000-0000-0000-0000000e0001
    private static UUID id(String suffix) {
        return UUID.fromString("00000000-0000-0000-0000-" + "0".repeat(12 - suffix.length()) + suffix);
    }
}
