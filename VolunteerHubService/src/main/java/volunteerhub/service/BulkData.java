package volunteerhub.service;

import volunteerhub.domain.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Random;
import java.util.UUID;

// 1000 organisations, 1000 events and 1000 volunteers, added once with the demo data
// (phase 3: 1000 unique records in each domain model table)
// names, cities and dates are mixed with a Random with a fixed seed, so the data is the same at every reset
// the emails and websites use example.ch (a domain reserved for examples), password is "password" for everyone
final class BulkData {

    static final int COUNT = 1000;

    private static final String[] FIRST_NAMES = {"Lucas", "Emma", "Noah", "Mia", "Liam", "Lina", "Elias", "Sofia",
            "Louis", "Chloé", "Gabriel", "Léa", "Luca", "Alice", "Nathan", "Julia", "Samuel", "Laura", "David",
            "Sara", "Matteo", "Anna", "Hugo", "Elena", "Jonas", "Zoé", "Leon", "Inès", "Adrien", "Nora"};

    private static final String[] LAST_NAMES = {"Müller", "Meier", "Schmid", "Keller", "Weber", "Huber", "Favre",
            "Rochat", "Bonvin", "Rossi", "Bianchi", "Fontana", "Morel", "Girard", "Perrin", "Baumann", "Frei",
            "Gerber", "Moser", "Fischer", "Dubois", "Mercier", "Jaquet", "Pellet", "Monnier", "Steiner", "Brunner",
            "Zimmermann", "Lehmann", "Graf"};

    // city, postal code, street
    private static final String[][] PLACES = {
            {"Lausanne", "1003", "Rue de Bourg"}, {"Genève", "1204", "Rue du Rhône"},
            {"Zürich", "8001", "Bahnhofstrasse"}, {"Bern", "3011", "Kramgasse"},
            {"Basel", "4051", "Freie Strasse"}, {"Fribourg", "1700", "Rue de Lausanne"},
            {"Neuchâtel", "2000", "Rue du Seyon"}, {"Sion", "1950", "Rue du Grand-Pont"},
            {"Lugano", "6900", "Via Nassa"}, {"Luzern", "6004", "Weggisgasse"},
            {"Montreux", "1820", "Grand-Rue"}, {"Vevey", "1800", "Rue du Simplon"},
            {"Yverdon-les-Bains", "1400", "Rue du Lac"}, {"Nyon", "1260", "Rue de Rive"},
            {"St. Gallen", "9000", "Marktgasse"}, {"Winterthur", "8400", "Marktgasse"},
            {"Biel/Bienne", "2502", "Nidaugasse"}, {"La Chaux-de-Fonds", "2300", "Avenue Léopold-Robert"},
            {"Martigny", "1920", "Avenue de la Gare"}, {"Morges", "1110", "Grand-Rue"}};

    private static final String[] ORG_TYPES = {"Festival", "Association", "Collectif", "Fondation", "Théâtre",
            "Ciné-club", "Compagnie", "Club", "Atelier", "Ensemble"};

    private static final String[] THEMES = {"des Arts", "Jazz", "Danse", "Cinéma", "Musiques Actuelles", "Théâtre",
            "Photo", "Art Urbain", "Folk", "Classique", "Électro", "Cirque", "Marionnettes", "Opéra", "Rock"};

    private static final String[] EVENT_KINDS = {"Festival", "Weekend", "Nights", "Days", "Open Air",
            "Season Opening", "Workshop Week", "Gala", "Tour", "Market"};

    private static final String[] MISSIONS = {"welcoming the audience", "running the bar", "ticket office",
            "setting up the stage", "guiding the artists", "cleaning up after the shows", "access control",
            "the merchandise stand", "the kitchen", "driving the guests"};

    private BulkData() {
    }

    static void populate(ApplicationState state, String hashedPassword) {
        var random = new Random(2026);
        var today = LocalDate.now();
        var categories = state.getCategories();
        var publishedEvents = new ArrayList<UUID>();

        // 1000 organisations, each with one event
        for (int i = 1; i <= COUNT; i++) {
            var number = String.format("%04d", i);
            var place = PLACES[random.nextInt(PLACES.length)];
            var orgName = pick(random, ORG_TYPES) + " " + pick(random, THEMES) + " " + place[0] + " " + number;
            var organisation = new Organisation(id("org", i), pick(random, FIRST_NAMES), pick(random, LAST_NAMES),
                    "contact" + number + "@org.example.ch", "org" + number, hashedPassword,
                    orgName, "+41 21 555 " + number, "https://org" + number + ".example.ch");
            state.importOrganisation(organisation);

            var start = today.plusDays(5 + random.nextInt(360));
            var end = start.plusDays(random.nextInt(5));
            var category = categories.get(random.nextInt(categories.size()));
            var event = new Event(id("event", i), organisation.getUUID(),
                    orgName.substring(0, orgName.lastIndexOf(' ')) + " " + pick(random, EVENT_KINDS) + " " + start.getYear(),
                    "Volunteers are needed for " + pick(random, MISSIONS) + " and " + pick(random, MISSIONS) + ".",
                    new Address(place[2] + " " + (1 + random.nextInt(80)), place[1], place[0]),
                    start, end, category, 5 + random.nextInt(96),
                    "https://org" + number + ".example.ch/volunteers");
            // 70% published, 15% pending, 10% closed, 5% refused
            int r = random.nextInt(100);
            var status = r < 70 ? EventStatus.PUBLISHED : r < 85 ? EventStatus.PENDING
                    : r < 95 ? EventStatus.CLOSED : EventStatus.REFUSED;
            state.importEvent(event, status);
            if (status == EventStatus.PUBLISHED) {
                publishedEvents.add(event.getEventId());
            }
        }

        // 1000 volunteers with 1 or 2 preferred categories, sometimes a city, and 0 to 3 saved events
        for (int i = 1; i <= COUNT; i++) {
            var number = String.format("%04d", i);
            var firstName = pick(random, FIRST_NAMES);
            var lastName = pick(random, LAST_NAMES);
            var place = PLACES[random.nextInt(PLACES.length)];
            var volunteer = new Volunteer(id("volunteer", i), firstName, lastName,
                    "volunteer" + number + "@mail.example.ch", "volunteer" + number, hashedPassword,
                    new Address(place[2] + " " + (1 + random.nextInt(80)), place[1], place[0]));
            volunteer.addPreferredCategory(categories.get(random.nextInt(categories.size())));
            if (random.nextBoolean()) {
                volunteer.addPreferredCategory(categories.get(random.nextInt(categories.size())));
            }
            if (random.nextBoolean()) {
                volunteer.setPreferredLocation(place[0]);
            }
            state.importVolunteer(volunteer);

            int saved = random.nextInt(4);
            for (int s = 0; s < saved; s++) {
                state.saveEvent(volunteer.getUUID(), publishedEvents.get(random.nextInt(publishedEvents.size())));
            }
        }
    }

    private static String pick(Random random, String[] values) {
        return values[random.nextInt(values.length)];
    }

    // same id at every reset: "org-1" -> always the same UUID
    private static UUID id(String kind, int i) {
        return UUID.nameUUIDFromBytes((kind + "-" + i).getBytes(StandardCharsets.UTF_8));
    }
}
