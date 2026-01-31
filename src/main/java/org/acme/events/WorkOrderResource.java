package org.acme.events;

import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.Instant;

/**
 * REST resource for work order operations that publish events.
 */
@Path("/api/work-orders")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WorkOrderResource {

    @Inject
    EventPublisher eventPublisher;

    /**
     * Update a work order's status and publish an event.
     */
    @PUT
    @Path("/{workOrderId}/status")
    public Response updateStatus(
            @PathParam("workOrderId") String workOrderId,
            StatusUpdateRequest request) {

        // Create the event
        WorkOrderStatusChanged event = new WorkOrderStatusChanged();
        event.setWorkOrderId(workOrderId);
        event.setPreviousStatus(request.previousStatus);
        event.setNewStatus(request.newStatus);
        event.setUpdatedAt(Instant.now().toString());
        event.setUpdatedBy(request.updatedBy);

        try {
            // Validate and publish the event
            eventPublisher.publish(event);

            return Response.ok(new StatusUpdateResponse(
                    workOrderId,
                    request.newStatus.name(),
                    "Status updated and event published"
            )).build();
        } catch (EventPublisher.EventValidationException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(new ErrorResponse("VALIDATION_ERROR", e.getMessage()))
                    .build();
        } catch (EventPublisher.EventPublishException e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(new ErrorResponse("PUBLISH_ERROR", e.getMessage()))
                    .build();
        }
    }

    public static class StatusUpdateRequest {
        public WorkOrderStatusChanged.WorkOrderStatus previousStatus;
        public WorkOrderStatusChanged.WorkOrderStatus newStatus;
        public String updatedBy;
    }

    public static class StatusUpdateResponse {
        public String workOrderId;
        public String newStatus;
        public String message;

        public StatusUpdateResponse(String workOrderId, String newStatus, String message) {
            this.workOrderId = workOrderId;
            this.newStatus = newStatus;
            this.message = message;
        }
    }

    public static class ErrorResponse {
        public String code;
        public String message;

        public ErrorResponse(String code, String message) {
            this.code = code;
            this.message = message;
        }
    }
}
