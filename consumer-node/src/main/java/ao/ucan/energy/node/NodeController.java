package ao.ucan.energy.node;

import ao.ucan.energy.node.dto.*;
import jakarta.validation.Valid;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class NodeController {
    private final NodeService service;

    public NodeController(NodeService service) {
        this.service = service;
    }

    @GetMapping("/node")
    public NodeView node() {
        return service.view();
    }

    @PostMapping("/devices")
    @ResponseStatus(HttpStatus.CREATED)
    public NodeView add(@Valid @RequestBody DeviceRequest request) {
        return service.add(request);
    }

    @PutMapping("/devices/{id}")
    public NodeView update(@PathVariable("id") String id, @Valid @RequestBody DeviceRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/devices/{id}/status")
    public NodeView status(@PathVariable("id") String id, @Valid @RequestBody StatusRequest request) {
        return service.status(id, request);
    }

    @DeleteMapping("/devices/{id}")
    public NodeView delete(@PathVariable("id") String id) {
        return service.delete(id);
    }

    @ExceptionHandler(NoSuchElementException.class)
    ProblemDetail missing(NoSuchElementException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
