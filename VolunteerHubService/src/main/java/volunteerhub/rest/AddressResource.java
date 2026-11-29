package volunteerhub.rest;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import volunteerhub.domain.Address;
import volunteerhub.service.AddressService;

import java.util.List;

// search of official Swiss addresses, used by the webapp's address autocomplete
@Path("/addresses")
@Produces(MediaType.APPLICATION_JSON)
public class AddressResource {

    @Inject
    private AddressService addresses;

    @GET
    public List<Address> search(@QueryParam("query") String query) {
        return addresses.search(query);
    }
}