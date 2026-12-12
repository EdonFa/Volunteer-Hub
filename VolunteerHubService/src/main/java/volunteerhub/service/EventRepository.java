package volunteerhub.service;

import jakarta.annotation.Resource;
import jakarta.enterprise.context.ApplicationScoped;
import volunteerhub.domain.Address;
import volunteerhub.domain.Category;
import volunteerhub.domain.Event;
import volunteerhub.domain.EventStatus;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@ApplicationScoped
public class EventRepository {
    @Resource(lookup = "java:app/jdbc/VolunteerHub")
    private DataSource dataSource;

    void initialize(Collection<Event> demoEvents) {
        try (var connection = dataSource.getConnection()) {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS events (
                            event_id CHAR(36) PRIMARY KEY,
                            organisation_id CHAR(36) NOT NULL,
                            title TEXT NOT NULL,
                            description TEXT,
                            street TEXT,
                            postal_code TEXT,
                            city TEXT NOT NULL,
                            start_date DATE NOT NULL,
                            end_date DATE NOT NULL,
                            category_key VARCHAR(255) COLLATE utf8mb4_bin NOT NULL,
                            volunteers_needed INT NOT NULL,
                            recruitment_link TEXT NOT NULL,
                            status VARCHAR(20) NOT NULL,
                            FOREIGN KEY (category_key) REFERENCES categories(title_key)
                        ) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS volunteerhub_seed (
                            seed_name VARCHAR(64) PRIMARY KEY
                        ) ENGINE=InnoDB
                        """);
            }
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement(
                    "INSERT IGNORE INTO volunteerhub_seed (seed_name) VALUES ('events-v1')")) {
                if (statement.executeUpdate() == 1) {
                    for (var event : demoEvents) {
                        save(connection, event);
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw failure("initialize", e);
        }
    }

    List<Event> findAll() {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT e.*, c.title AS category_title, c.description AS category_description
                     FROM events e JOIN categories c ON c.title_key = e.category_key
                     ORDER BY e.event_id
                     """);
             var rows = statement.executeQuery()) {
            var result = new ArrayList<Event>();
            while (rows.next()) {
                var event = new Event(UUID.fromString(rows.getString("event_id")),
                        UUID.fromString(rows.getString("organisation_id")),
                        rows.getString("title"), rows.getString("description"),
                        new Address(rows.getString("street"), rows.getString("postal_code"), rows.getString("city")),
                        rows.getObject("start_date", LocalDate.class), rows.getObject("end_date", LocalDate.class),
                        new Category(rows.getString("category_title"), rows.getString("category_description")),
                        rows.getInt("volunteers_needed"), rows.getString("recruitment_link"));
                event.setStatus(EventStatus.valueOf(rows.getString("status")));
                result.add(event);
            }
            return result;
        } catch (SQLException e) {
            throw failure("read", e);
        }
    }

    void save(Event event) {
        try (var connection = dataSource.getConnection()) {
            save(connection, event);
        } catch (SQLException e) {
            throw failure("write", e);
        }
    }

    private void save(Connection connection, Event event) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO events (event_id, organisation_id, title, description, street, postal_code,
                    city, start_date, end_date, category_key, volunteers_needed, recruitment_link, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) AS incoming
                ON DUPLICATE KEY UPDATE title = incoming.title, description = incoming.description,
                    street = incoming.street, postal_code = incoming.postal_code, city = incoming.city,
                    start_date = incoming.start_date, end_date = incoming.end_date,
                    category_key = incoming.category_key, volunteers_needed = incoming.volunteers_needed,
                    recruitment_link = incoming.recruitment_link, status = incoming.status
                """)) {
            var location = event.getLocation();
            statement.setString(1, event.getEventId().toString());
            statement.setString(2, event.getOrganisationId().toString());
            statement.setString(3, event.getTitle());
            statement.setString(4, event.getDescription());
            statement.setString(5, location.getStreet());
            statement.setString(6, location.getPostalCode());
            statement.setString(7, location.getCity());
            statement.setObject(8, event.getStartDate());
            statement.setObject(9, event.getEndDate());
            statement.setString(10, event.getCategory().getTitle().trim().toLowerCase(Locale.ROOT));
            statement.setInt(11, event.getVolunteersNeeded());
            statement.setString(12, event.getRecruitmentLink());
            statement.setString(13, event.getStatus().name());
            statement.executeUpdate();
        }
    }

    void delete(UUID id) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("DELETE FROM events WHERE event_id = ?")) {
            statement.setString(1, id.toString());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw failure("delete", e);
        }
    }

    private IllegalStateException failure(String operation, SQLException e) {
        return new IllegalStateException("Could not " + operation + " MySQL events", e);
    }
}
