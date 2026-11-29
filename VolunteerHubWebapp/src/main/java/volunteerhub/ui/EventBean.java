package volunteerhub.ui;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import volunteerhub.VolunteerHubService;
import volunteerhub.domain.Event;
import volunteerhub.domain.Organisation;
import volunteerhub.domain.WeatherReport;

import java.io.Serializable;
import java.util.UUID;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Named
@ViewScoped
public class EventBean implements Serializable {

    @Inject
    private VolunteerHubService service;
    @Inject
    private LoginBean loginBean;

    private String id;
    private Event event;
    private Organisation organisation;
    private WeatherReport weather;
    private boolean saved;   // is it in the saved events of the logged in volunteer

    public WeatherReport getWeather() { return weather; }

    public void load() {
        event = service.getEvent(UUID.fromString(id));
        organisation = service.getOrganisation(event.getOrganisationId());
        try {
            weather = service.getWeather(event.getEventId());
        } catch (Exception e) {
            weather = null;   // weather down (502): page still works
        }
        saved = false;
        if (loginBean.isVolunteer()) {
            for (Event e : service.getSavedEvents(loginBean.getUser().getId())) {
                if (e.getEventId().equals(event.getEventId())) saved = true;
            }
        }
    }

    // same star as on the home page
    public void toggleSave() {
        UUID me = loginBean.getUser().getId();
        try {
            if (saved) {
                service.removeSavedEvent(me, event.getEventId());
            } else {
                service.saveEvent(me, event.getEventId());
            }
            saved = !saved;
        } catch (Exception ex) {
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(FacesMessage.SEVERITY_ERROR, "Action failed", ex.getMessage()));
        }
    }

    // true when the logged in organisation is the one that posted this event
    public boolean isMine() {
        return loginBean.isOrganisation() && event.getOrganisationId().equals(loginBean.getUser().getId());
    }

    public boolean isSaved() { return saved; }

    // change weather date format
    public String formatDate(String isoDate) {
        return LocalDate.parse(isoDate).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Event getEvent() { return event; }
    public Organisation getOrganisation() { return organisation; }
}