package ao.ucan.energy.coordinator;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/network")
public class NetworkController {
    private final CoordinatorService service;

    public NetworkController(CoordinatorService service) {
        this.service = service;
    }

    @GetMapping
    public CoordinatorService.NetworkView network() {
        return service.network();
    }

    @DeleteMapping("/participants/{id}")
    public void forget(@PathVariable("id") String id) {
        service.forget(id);
    }
}
