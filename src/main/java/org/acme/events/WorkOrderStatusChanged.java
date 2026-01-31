package org.acme.events;

import com.fasterxml.jackson.annotation.JsonClassDescription;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.fullbay.idp.eventschema.annotation.EventSchema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Event published when a work order's status changes.
 */
@EventSchema(name = "WorkOrderStatusChanged", version = 1)
@JsonClassDescription("Event published when a work order's status changes")
public class WorkOrderStatusChanged {

    @NotNull
    @JsonPropertyDescription("Unique identifier for the work order")
    private String workOrderId;

    @NotNull
    @JsonPropertyDescription("Previous status of the work order")
    private WorkOrderStatus previousStatus;

    @NotNull
    @JsonPropertyDescription("New status of the work order")
    private WorkOrderStatus newStatus;

    @NotNull
    @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z$")
    @JsonPropertyDescription("ISO 8601 timestamp when the status change occurred")
    private String updatedAt;

    @JsonPropertyDescription("User ID who triggered the status change, if applicable")
    private String updatedBy;

    public WorkOrderStatusChanged() {
    }

    public String getWorkOrderId() {
        return workOrderId;
    }

    public void setWorkOrderId(String workOrderId) {
        this.workOrderId = workOrderId;
    }

    public WorkOrderStatus getPreviousStatus() {
        return previousStatus;
    }

    public void setPreviousStatus(WorkOrderStatus previousStatus) {
        this.previousStatus = previousStatus;
    }

    public WorkOrderStatus getNewStatus() {
        return newStatus;
    }

    public void setNewStatus(WorkOrderStatus newStatus) {
        this.newStatus = newStatus;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public enum WorkOrderStatus {
        DRAFT,
        OPEN,
        IN_PROGRESS,
        PENDING_PARTS,
        COMPLETED,
        INVOICED,
        CLOSED
    }
}
