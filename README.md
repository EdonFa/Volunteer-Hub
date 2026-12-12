# Volunteer-Hub
VolunteerHub is a volunteering opportunity board for cultural institutions, festivals, and associations. It works like a job board for volunteers.

## Projects

- `VolunteerHubDomain`: domain model (plain Java + JUnit tests), see its README
- `VolunteerHubService`: REST web service (Payara in Docker + Postman collection), see its README
- `VolunteerHubWebapp`: web interface (Jakarta Faces + PrimeFaces), it talks to the service over REST

## Run it

```
cd VolunteerHubDomain && mvn install -DskipTests && cd ..
cd VolunteerHubService && mvn package && cd ..
cd VolunteerHubWebapp && mvn package && cd ..
docker compose up -d --build --force-recreate
```

Payara deploys both wars automatically (about a minute), then open http://localhost:8081/VolunteerHubWebapp/

Build both WAR files before starting Compose. The Payara image includes Connector/J.
The service WAR defines java:app/jdbc/VolunteerHub at deployment. No manual asadmin steps.
For local demos only: set VOLUNTEERHUB_DB_PASSWORD before first startup to override
the demo password. Keep it unchanged when reusing the MySQL volume.
Events and categories use MySQL; accounts and preferences are still in memory.

Check http://localhost:8081/VolunteerHubService/api/categories and create an event
as marie. Restart with `docker compose restart payara`, then sign in again and
check My events. Avoid `docker compose down -v` as it deletes the database volume.

## Demo accounts

Password is `password` for every account.

| Role | Usernames |
|---|---|
| Administrator | `admin` |
| Organisations | `marie` (Les Urbaines), `karim` (Festival Antigel), `sophie` (Prix de Lausanne), `julie` (Black Movie), `nicolas` (Cully Jazz Festival), `anna` (Festival Images Vevey) |
| Volunteers | `lea`, `tom` |

The demo events are real Swiss festivals with their real dates and volunteer pages, so the "Apply" links work.
The contact people and emails of the organisations are made up.

## Web app (Phase 2)

Jakarta Faces pages with PrimeFaces components. The web app never touches the data directly:
every action goes through the REST service (`VolunteerHubService.java` in the web app is the REST client).

### Everyone
- **Home**: the published events, filtered by category (drop-down) and city (autocomplete).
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
  to suspend, reactivate or remove.

### Rules in the web app
- Each page checks the role before it is shown, anyone else is sent to the login page.
  An organisation can only edit its own events.
- Unknown pages, missing events and expired sessions show a VolunteerHub error page instead of the server one.
- Dates are shown as dd.MM.yyyy everywhere.

### PrimeFaces components used
Basic: `outputLabel`, `inputText`, `commandButton`.
Extra: `selectOneMenu`, `autoComplete`, `dataTable`, `tabView`, `datePicker`, `inputNumber`, `inputTextarea`,
`password` (with strength feedback), `selectOneRadio`, `selectCheckboxMenu`, `confirmDialog`, `linkButton`,
`tag`, `messages`.
