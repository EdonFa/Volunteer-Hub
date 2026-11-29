package volunteerhub.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import volunteerhub.domain.Address;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

// calls the swisstopo search API (geo.admin.ch) with the JAX-RS client
// to find official Swiss addresses that match the text typed by the user
@ApplicationScoped
public class AddressService {

    private static final String SEARCH_URL = "https://api3.geo.admin.ch/rest/services/api/SearchServer";
    private static final int MAX_RESULTS = 10;

    public List<Address> search(String query) {
        var addresses = new ArrayList<Address>();
        if (query == null || query.trim().length() < 3) {
            return addresses;   // too short to search
        }

        Client client = ClientBuilder.newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build();
        try {
            var answer = getJson(client.target(SEARCH_URL)
                    .queryParam("searchText", query.trim())
                    .queryParam("type", "locations")
                    .queryParam("origins", "address")
                    .queryParam("limit", MAX_RESULTS)
                    .request(MediaType.APPLICATION_JSON)
                    .get(String.class));
            var results = answer.getJsonArray("results");
            for (int i = 0; i < results.size(); i++) {
                var label = results.getJsonObject(i).getJsonObject("attrs").getString("label", "");
                var address = fromLabel(label);
                if (address != null) {
                    addresses.add(address);
                }
            }
            return addresses;
        } catch (ProcessingException | WebApplicationException | ClassCastException | NullPointerException e) {
            // api down or weird answer -> 502 Bad Gateway
            throw new WebApplicationException("The address service is not available right now ("
                    + e.getMessage() + ")", Response.Status.BAD_GATEWAY);
        } finally {
            client.close();
        }
    }

    private static Address fromLabel(String label) {
        int open = label.indexOf("<b>");
        int close = label.indexOf("</b>");
        if (open < 0 || close < open) {
            return null;
        }
        String street = label.substring(0, open).trim();
        String place = label.substring(open + 3, close).trim();
        int space = place.indexOf(' ');
        if (space < 0) {
            return null;
        }
        return new Address(street, place.substring(0, space), place.substring(space + 1));
    }

    private static JsonObject getJson(String text) {
        try (var reader = Json.createReader(new StringReader(text))) {
            return reader.readObject();
        }
    }
}