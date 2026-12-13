# Volunteer-Hub
VolunteerHub is a volunteering opportunity board for cultural institutions, festivals, and associations. It works like a job board for volunteers.

## Projects

- `VolunteerHubDomain`: domain model (Java + JUnit tests), with the JPA annotations that map it to MySQL, see its README
- `VolunteerHubService`: REST web service (Payara in Docker + Postman collection), it saves every domain object in MySQL with JPA, see its README
- `VolunteerHubWebapp`: web interface (Jakarta Faces + PrimeFaces), it talks to the service over REST

## Run it

```
cd VolunteerHubDomain && mvn install -DskipTests && cd ..
cd VolunteerHubService && mvn package && cd ..
cd VolunteerHubWebapp && mvn package && cd ..
docker compose up -d --build --force-recreate
```

Payara deploys both wars automatically (about a minute), then open http://localhost:8081/VolunteerHubWebapp/

Build the WAR files before starting Compose. Compose starts two containers:
`mysql` (MySQL 8.4, the database `volunteerhub`) and `payara` (the server, with the MySQL driver).
The service WAR defines the connection pool and `java:app/jdbc/VolunteerHub` itself (`glassfish-resources.xml`),
so there are no manual asadmin steps.

On the very first start the database is empty: the service creates the tables and adds the demo data
plus the 3000 generated records (see Persistence below). The first page can take about a minute.

| What | Where |
|---|---|
| Web app | http://localhost:8081/VolunteerHubWebapp/ |
| REST service | http://localhost:8081/VolunteerHubService/api/ |
| Payara admin console | https://localhost:4849 (`admin` / `admin`) |
| MySQL (e.g. MySQL Workbench) | host `127.0.0.1`, port `3307`, user `volunteerhub`, password `volunteerhub-local`, schema `volunteerhub` |

- `docker compose down` then `docker compose up -d`: the data is kept (it is in the Docker volume `volunteerhub-mysql`).
- http://localhost:8081/VolunteerHubService/api/service/reset empties the tables and adds the demo data and the
  generated records again. Accounts created by hand are deleted. Log out in the web app before a reset.
- `docker compose down -v` deletes the database volume too, the next start begins with an empty database.
- For local demos only: set `VOLUNTEERHUB_DB_PASSWORD` before the first start to change the database password.
  Keep it unchanged when you reuse the MySQL volume.

## Demo accounts

Password is `password` for every account.

| Role | Usernames |
|---|---|
| Administrator | `admin` |
| Organisations | `marie` (Les Urbaines), `karim` (Festival Antigel), `sophie` (Prix de Lausanne), `julie` (Black Movie), `nicolas` (Cully Jazz Festival), `anna` (Festival Images Vevey) |
| Volunteers | `lea`, `tom` |

The demo events are real Swiss festivals with their real dates and volunteer pages, so the "Apply" links work.
The contact people and emails of the organisations are made up.

There are also 1000 generated organisations (`org0001` to `org1000`) and 1000 generated volunteers
(`volunteer0001` to `volunteer1000`), with the same password `password`. Their emails and websites use the
domain `example.ch`, which is reserved for examples.

## Persistence (Phase 3)

Every domain object is saved in MySQL with **Jakarta Persistence (JPA)**, following the persistence branch of StudyBuddy.
The tables are generated from the annotated domain classes when the service starts.

### Domain classes and tables

| Class | Annotations | Table(s) |
|---|---|---|
| `User` | `@Entity`, `@Inheritance(JOINED)`, `@Id` on the UUID | `USER` (common fields, `DTYPE` says which subclass) |
| `Volunteer` | `@Entity`, `@Embedded` address, two `@ManyToMany` | `VOLUNTEER`, `VOLUNTEER_CATEGORY` (preferred categories), `SAVED_EVENT` (saved events) |
| `Organisation` | `@Entity` | `ORGANISATION` |
| `Administrator` | `@Entity` | `ADMINISTRATOR` |
| `Event` | `@Entity`, `@Embedded` location, `@ManyToOne` category, `@Enumerated` status | `EVENT` (with `ORGANISATIONID` and `CATEGORY_TITLE`) |
| `Category` | `@Entity`, `@Id` on the title | `CATEGORY` |
| `Address` | `@Embeddable` | no table, its fields are columns of `VOLUNTEER` and `EVENT` |

Statuses are stored as text (`PUBLISHED`, `ACTIVE`...). The list of events of an organisation is not a column:
it is rebuilt from `EVENT.ORGANISATIONID` when the service starts.

### How the service uses it

- `src/main/resources/META-INF/persistence.xml`: the persistence unit `VolunteerHubPU` (JTA) on the data source
  `java:app/jdbc/VolunteerHub`, with `schema-generation` set to `create`.
- `ApplicationState` has an `EntityManager` (`@PersistenceContext`) and is `@Transactional`.
  Like in StudyBuddy it keeps the objects in maps for fast reading: at startup it loads every table into the maps,
  and every change made through the REST service (sign up, profile, preferences, saved events, events,
  accept / refuse, suspend, remove...) is also written to the database with `em.merge` or `em.remove`.
- `DemoData` adds the demo accounts and events, `BulkData` adds the generated records.

### Generated records

`BulkData` creates 1000 organisations with one event each and 1000 volunteers, with a fixed random seed so the data
is the same after every reset. About 70% of the events are published, the others are pending, closed or refused.
The volunteers get 1 or 2 preferred categories, sometimes a city, and 0 to 3 saved events.

```sql
SELECT COUNT(*) FROM volunteerhub.VOLUNTEER;     -- 1002
SELECT COUNT(*) FROM volunteerhub.ORGANISATION;  -- 1006
SELECT COUNT(*) FROM volunteerhub.EVENT;         -- 1006
```

### Check that the data persists

1. Sign up a new volunteer, choose a preferred category on My profile and save an event with the star.
2. `docker compose down`, then `docker compose up -d`.
3. Log in again: the account, the preference and the saved event are still there.
   In MySQL Workbench they are visible in `USER`, `VOLUNTEER`, `VOLUNTEER_CATEGORY` and `SAVED_EVENT`.

## Web app (Phase 2)

Jakarta Faces pages with PrimeFaces components. The web app never touches the data directly:
every action goes through the REST service (`VolunteerHubService.java` in the web app is the REST client).

### Everyone
- **Home**: the published events, filtered by category (drop-down) and city (autocomplete), 10 per page.
- **Event page**: details, status, weather forecast from Open-Meteo when the event is less than 16 days away,
  and an "Apply" button that opens the organiser's volunteer page while recruitment is open.
- **Sign up** as a volunteer or an organisation (radio buttons, the organisation fields appear when needed), **Log in**.

### Volunteer
- Save events with the star on the home page or on the event page.
- **My profile**: preferred categories (checkbox menu) and city, saved events, and recommendations.
  Recommended events are also tagged and shown first on the home page.

### Organisation
- **My events**: table of its events with their status, to view, edit, close the recruitment or delete them
  (with a confirmation dialog).
- **Create / edit an event**: the address field suggests real Swiss addresses, dates are picked in a calendar.
  A new or edited event waits for an administrator before it is published.

### Administrator
- **Administration** in three tabs: pending events to accept or refuse, all events, and all accounts
  to suspend, reactivate or remove. Each table shows 10 rows per page.

### Rules in the web app
- Each page checks the role before it is shown, anyone else is sent to the login page.
  An organisation can only edit its own events.
- Unknown pages, missing events and expired sessions show a VolunteerHub error page instead of the server one.
- Dates are shown as dd.MM.yyyy everywhere.

### PrimeFaces components used
Basic: `outputLabel`, `inputText`, `commandButton`.
Extra: `selectOneMenu`, `autoComplete`, `dataTable` (with paginator), `dataView` (with paginator), `tabView`, `datePicker`, `inputNumber`, `inputTextarea`,
`password` (with strength feedback), `selectOneRadio`, `selectCheckboxMenu`, `confirmDialog`, `linkButton`,
`tag`, `messages`.
