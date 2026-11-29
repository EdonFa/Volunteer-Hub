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
docker compose up -d --force-recreate
```

Payara deploys both wars automatically (about a minute), then open http://localhost:8080/VolunteerHubWebapp/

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

Pages: Home (events with filters), Event (details + weather), Log in, Sign up, My profile (volunteer),
My events and Create / edit event (organisation), Administration (admin).

Changes in the latest version:

- Each protected page checks the role before it is shown: Profile for volunteers, My events and
  Create event for organisations, Administration for admins. Anyone else is sent to the login page.
- An organisation can only edit its own events.
- Own error page (unknown page, missing event, expired session) instead of the server error.
- The event page shows the status. "Apply" is only shown while the event is open, volunteers can save
  the event from there and the organisation that posted it gets an "Edit" button. "Back" returns to
  the previous page.
- Profile: saved events and recommendations are two separate cards, with a clearer message when nothing
  new matches the preferences.
- Dates can't be picked in the past when creating an event.
- Same date format (dd.MM.yyyy) everywhere, also in the weather message.
- Colours of the PrimeFaces components matched to the app (teal instead of the default blue).
- Links between Log in and Sign up, logged in users are sent home from these two pages.
- No session id in the URL anymore.
- Demo data replaced by real events (see above).
