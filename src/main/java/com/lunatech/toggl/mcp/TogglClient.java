package com.lunatech.toggl.mcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.annotation.RegisterProvider;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import java.util.List;
import java.util.Map;

@RegisterRestClient(configKey = "toggl-api")
@RegisterProvider(TogglAuthFilter.class)
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public interface TogglClient {

    // -------------------------------------------------------------------------
    // Me / profile
    // -------------------------------------------------------------------------

    @GET
    @Path("/me")
    Me getMe();

    // -------------------------------------------------------------------------
    // Time entries
    // -------------------------------------------------------------------------

    /**
     * List recent time entries for the authenticated user.
     *
     * @param startDate  ISO-8601 date (e.g. "2024-01-01"), optional
     * @param endDate    ISO-8601 date (e.g. "2024-01-31"), optional
     * @param meta       if true includes additional meta (project/client names), optional
     */
    @GET
    @Path("/me/time_entries")
    List<TimeEntry> listTimeEntries(
            @QueryParam("start_date") String startDate,
            @QueryParam("end_date") String endDate,
            @QueryParam("meta") Boolean meta);

    /** Returns the currently running time entry, or null if none. */
    @GET
    @Path("/me/time_entries/current")
    TimeEntry getCurrentTimeEntry();

    /**
     * Create a new time entry in a workspace.
     * Set duration to -1 and omit stop to start a running entry.
     */
    @POST
    @Path("/workspaces/{workspaceId}/time_entries")
    TimeEntry createTimeEntry(
            @PathParam("workspaceId") long workspaceId,
            TimeEntryRequest body);

    /** Stop a running time entry. */
    @PATCH
    @Path("/workspaces/{workspaceId}/time_entries/{timeEntryId}/stop")
    TimeEntry stopTimeEntry(
            @PathParam("workspaceId") long workspaceId,
            @PathParam("timeEntryId") long timeEntryId,
            Object body);

    /** Delete a time entry. */
    @DELETE
    @Path("/workspaces/{workspaceId}/time_entries/{timeEntryId}")
    void deleteTimeEntry(
            @PathParam("workspaceId") long workspaceId,
            @PathParam("timeEntryId") long timeEntryId);

    // -------------------------------------------------------------------------
    // Projects (workspace-scoped)
    // -------------------------------------------------------------------------

    @GET
    @Path("/workspaces/{workspaceId}/projects")
    List<Project> listProjects(
            @PathParam("workspaceId") long workspaceId,
            @QueryParam("active") Boolean active);

    // -------------------------------------------------------------------------
    // Data records
    // -------------------------------------------------------------------------

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Me(
            long id,
            String email,
            @JsonProperty("fullname") String fullName,
            @JsonProperty("default_workspace_id") long defaultWorkspaceId,
            String timezone) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TimeEntry(
            long id,
            @JsonProperty("workspace_id") long workspaceId,
            @JsonProperty("project_id") Long projectId,
            String description,
            String start,
            String stop,
            /** Positive = finished (seconds). Negative = still running. */
            long duration,
            List<String> tags,
            boolean billable,
            @JsonProperty("at") String updatedAt) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TimeEntryRequest(
            @JsonProperty("workspace_id") long workspaceId,
            @JsonProperty("project_id") Long projectId,
            String description,
            String start,
            /** -1 for a running entry, positive integer (seconds) otherwise. */
            long duration,
            String stop,
            List<String> tags,
            boolean billable,
            @JsonProperty("created_with") String createdWith) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Project(
            long id,
            @JsonProperty("workspace_id") long workspaceId,
            String name,
            boolean active,
            boolean billable,
            @JsonProperty("client_id") Long clientId,
            String color) {}
}
