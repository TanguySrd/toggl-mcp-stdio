package com.lunatech.toggl.mcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.annotation.RegisterProvider;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import java.util.List;

@RegisterRestClient(configKey = "toggl-reports-api")
@RegisterProvider(TogglAuthFilter.class)
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public interface TogglReportsClient {

    /**
     * Summary report: totals grouped by project/user/tag.
     */
    @POST
    @Path("/workspace/{workspaceId}/summary/time_entries")
    SummaryReport getSummaryReport(
            @PathParam("workspaceId") long workspaceId,
            ReportRequest body);

    /**
     * Detailed report: individual time entries with pagination.
     */
    @POST
    @Path("/workspace/{workspaceId}/search/time_entries")
    List<DetailedEntry> getDetailedReport(
            @PathParam("workspaceId") long workspaceId,
            ReportRequest body);

    // -------------------------------------------------------------------------
    // Request / Response records
    // -------------------------------------------------------------------------

    record ReportRequest(
            @JsonProperty("start_date") String startDate,
            @JsonProperty("end_date") String endDate,
            /** "day" | "week" | "month" | "year" | "period" */
            String resolution,
            @JsonProperty("project_ids") List<Long> projectIds,
            @JsonProperty("user_ids") List<Long> userIds,
            @JsonProperty("tag_ids") List<Long> tagIds,
            /** "tags" | "users" | "projects" | "clients" */
            @JsonProperty("grouping") String grouping,
            /** page number for detailed report (1-based) */
            @JsonProperty("page_number") Integer pageNumber) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SummaryReport(
            List<SummaryGroup> groups,
            @JsonProperty("total_grand") long totalGrandSeconds) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SummaryGroup(
            Long id,
            @JsonProperty("sub_groups") List<SummarySubGroup> subGroups) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SummarySubGroup(
            Long id,
            String title,
            long seconds) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DetailedEntry(
            long id,
            @JsonProperty("project_id") Long projectId,
            @JsonProperty("project") String project,
            @JsonProperty("client") String client,
            String description,
            String start,
            String end,
            long duration,
            List<String> tags,
            boolean billable) {}
}
