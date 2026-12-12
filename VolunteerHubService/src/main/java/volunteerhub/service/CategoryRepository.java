package volunteerhub.service;

import jakarta.annotation.Resource;
import jakarta.enterprise.context.ApplicationScoped;
import volunteerhub.domain.Category;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@ApplicationScoped
public class CategoryRepository {
    @Resource(lookup = "java:app/jdbc/VolunteerHub")
    private DataSource dataSource;

    void ensureTable() {
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS categories (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        title_key VARCHAR(255) COLLATE utf8mb4_bin NOT NULL UNIQUE,
                        title VARCHAR(255) NOT NULL,
                        description TEXT
                    ) DEFAULT CHARACTER SET utf8mb4
                    """);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not prepare the category table", e);
        }
    }

    List<Category> findAll() {
        var categories = new ArrayList<Category>();
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("SELECT title, description FROM categories ORDER BY id");
             var rows = statement.executeQuery()) {
            while (rows.next()) {
                categories.add(new Category(rows.getString("title"), rows.getString("description")));
            }
            return categories;
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read categories", e);
        }
    }

    Category find(String title) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("SELECT title, description FROM categories WHERE title_key = ?")) {
            statement.setString(1, key(title));
            try (var rows = statement.executeQuery()) {
                return rows.next() ? new Category(rows.getString("title"), rows.getString("description")) : null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not find the category", e);
        }
    }

    boolean insert(String title, String description) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(
                     "INSERT INTO categories (title_key, title, description) VALUES (?, ?, ?)")) {
            statement.setString(1, key(title));
            statement.setString(2, title);
            statement.setString(3, description);
            statement.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062 && "23000".equals(e.getSQLState())) {
                return false;
            }
            throw new IllegalStateException("Could not save the category", e);
        }
    }

    private static String key(String title) {
        return title.trim().toLowerCase(Locale.ROOT);
    }
} 
