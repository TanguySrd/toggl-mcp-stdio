package com.lunatech.toggl.mcp;

import io.quarkiverse.mcp.server.Tool;
import io.quarkiverse.mcp.server.ToolArg;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * MCP tools exposed to Claude Code / Claude Desktop.
 *
 * Time Entries:
 *   - get_current_timer      : what is running right now
 *   - list_time_entries      : list entries in a date range
 *   - start_timer            : start a new running entry
 *   - stop_timer             : stop the running entry
 *   - create_time_entry      : create a completed entry for a past time range
 *   - delete_time_entry      : delete an entry by id
 *   - list_projects          : list workspace projects
 *
 * Reports:
 *   - summary_report         : totals grouped by project/user/tag
 *   - detailed_report        : paginated individual entries
 */
@ApplicationScoped
public class TogglMcpTools {

    @RestClient
    TogglClient toggl;

    @RestClient
    TogglReportsClient reports;

    @ConfigProperty(name = "toggl.workspace-id", defaultValue = "0")
    long configuredWorkspaceId;

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private long resolveWorkspace(Long workspaceId) {
        if (workspaceId != null && workspaceId > 0) return workspaceId;
        if (configuredWorkspaceId > 0) return configuredWorkspaceId;
        // Fall back to the user's default workspace
        return toggl.getMe().defaultWorkspaceId();
    }

    private static String formatDuration(long seconds) {
        if (seconds < 0) return "running";
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        return String.format("%dh %02dm %02ds", h, m, s);
    }

    // -------------------------------------------------------------------------
    // Time Entry tools
    // -------------------------------------------------------------------------

    @Tool(description = """
            Returns the time entry that is currently running for the authenticated Toggl user,
            or a message saying no timer is active.
            """)
    String get_current_timer() {
        try {
            TogglClient.TimeEntry entry = toggl.getCurrentTimeEntry();
            if (entry == null) return "No timer is currently running.";
            return formatEntry(entry);
        } catch (jakarta.ws.rs.WebApplicationException e) {
            if (e.getResponse().getStatus() == 404) return "No timer is currently running.";
            throw e;
        }
    }

    @Tool(description = """
            Lists Toggl time entries for the authenticated user within an optional date range.
            Dates must be ISO-8601 (e.g. 2024-01-01). If omitted, returns the last 9 days
            (Toggl API default).
            """)
    String list_time_entries(
            @ToolArg(description = "Start date in ISO-8601 format, e.g. 2024-01-01. Optional.", required = false)
            String startDate,
            @ToolArg(description = "End date in ISO-8601 format, e.g. 2024-01-31. Optional.", required = false)
            String endDate) {

        List<TogglClient.TimeEntry> entries = toggl.listTimeEntries(startDate, endDate, true);
        if (entries == null || entries.isEmpty()) return "No time entries found for the given range.";

        StringBuilder sb = new StringBuilder();
        sb.append("Found ").append(entries.size()).append(" time entries:\n\n");
        for (TogglClient.TimeEntry e : entries) {
            sb.append(formatEntry(e)).append("\n---\n");
        }
        return sb.toString();
    }

    @Tool(description = """
            Starts a new running time entry in Toggl.
            Returns the created time entry details including its id.
            """)
    String start_timer(
            @ToolArg(description = "Short description of the work being tracked.")
            String description,
            @ToolArg(description = "Project id to associate with the entry. Use list_projects to find ids.")
            Long projectId,
            @ToolArg(description = "Optional workspace id. Defaults to the configured workspace or the user's default.", required = false)
            Long workspaceId,
            @ToolArg(description = "Comma-separated list of tags, e.g. \"meeting,client-x\". Optional.", required = false)
            String tags,
            @ToolArg(description = "Whether this entry is billable. Defaults to false.", required = false)
            Boolean billable) {

        long wsId = resolveWorkspace(workspaceId);
        String now = OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        List<String> tagList = (tags != null && !tags.isBlank())
                ? List.of(tags.split(","))
                : List.of();

        TogglClient.TimeEntryRequest req = new TogglClient.TimeEntryRequest(
                wsId, projectId, description, now,
                -1L, null, tagList,
                Boolean.TRUE.equals(billable), "toggl-mcp");

        TogglClient.TimeEntry created = toggl.createTimeEntry(wsId, req);
        return "Timer started:\n" + formatEntry(created);
    }

    @Tool(description = """
            Stops the currently running Toggl time entry.
            Returns the stopped entry with its total duration.
            """)
    String stop_timer(
            @ToolArg(description = "Optional workspace id. Defaults to the configured workspace or the user's default.", required = false)
            Long workspaceId) {

        TogglClient.TimeEntry current = toggl.getCurrentTimeEntry();
        if (current == null) return "No timer is currently running.";

        long wsId = resolveWorkspace(workspaceId != null ? workspaceId : current.workspaceId());
        try {
            TogglClient.TimeEntry stopped = toggl.stopTimeEntry(wsId, current.id(), Map.of());
            return "Timer stopped:\n" + formatEntry(stopped);
        } catch (jakarta.ws.rs.WebApplicationException e) {
            if (e.getResponse().getStatus() == 400) {
                return "Cannot stop timer: your workspace has required fields (e.g. project, tags) that must be filled before stopping. " +
                       "Assign the missing fields in the Toggl web app or via start_timer, then try again.";
            }
            throw e;
        }
    }

    @Tool(description = "Deletes a Toggl time entry by its numeric id.")
    String delete_time_entry(
            @ToolArg(description = "Numeric id of the time entry to delete.")
            long timeEntryId,
            @ToolArg(description = "Workspace id the entry belongs to. Defaults to the configured workspace.", required = false)
            Long workspaceId) {

        long wsId = resolveWorkspace(workspaceId);
        toggl.deleteTimeEntry(wsId, timeEntryId);
        return "Time entry " + timeEntryId + " deleted.";
    }

    @Tool(description = """
            Lists all projects in a Toggl workspace.
            Useful for finding project ids to use when starting a timer.
            """)
    String list_projects(
            @ToolArg(description = "Workspace id. Defaults to the configured workspace or the user's default.", required = false)
            Long workspaceId,
            @ToolArg(description = "If true, only return active projects. Defaults to true.", required = false)
            Boolean activeOnly) {

        long wsId = resolveWorkspace(workspaceId);
        boolean active = activeOnly == null || activeOnly;
        List<TogglClient.Project> projects = toggl.listProjects(wsId, active);

        if (projects == null || projects.isEmpty()) return "No projects found.";

        StringBuilder sb = new StringBuilder();
        sb.append("Projects in workspace ").append(wsId).append(":\n\n");
        for (TogglClient.Project p : projects) {
            sb.append("- [").append(p.id()).append("] ").append(p.name());
            if (p.billable()) sb.append(" (billable)");
            sb.append("\n");
        }
        return sb.toString();
    }

    @Tool(description = """
            Creates a completed time entry in Toggl for a specific time range.
            Useful for filling in your timesheet at the end of the day.
            startTime and stopTime accept either a full ISO-8601 datetime or a simple HH:mm
            (e.g. "09:00"), in which case today's date (or the given date) is used.
            Returns the created time entry details including its id.
            """)
    String create_time_entry(
            @ToolArg(description = "Short description of the work being tracked.")
            String description,
            @ToolArg(description = "Project id to associate with the entry. Use list_projects to find ids.")
            Long projectId,
            @ToolArg(description = "Start time: ISO-8601 datetime or HH:mm (e.g. 09:00).")
            String startTime,
            @ToolArg(description = "Stop time: ISO-8601 datetime or HH:mm (e.g. 10:00).")
            String stopTime,
            @ToolArg(description = "Date for HH:mm times, ISO-8601 (e.g. 2024-01-15). Defaults to today.", required = false)
            String date,
            @ToolArg(description = "Optional workspace id. Defaults to the configured workspace or the user's default.", required = false)
            Long workspaceId,
            @ToolArg(description = "Comma-separated list of tags, e.g. \"meeting,client-x\". Optional.", required = false)
            String tags,
            @ToolArg(description = "Whether this entry is billable. Defaults to false.", required = false)
            Boolean billable) {

        LocalDate entryDate = (date != null && !date.isBlank()) ? LocalDate.parse(date) : LocalDate.now();
        OffsetDateTime start = parseTimeArg(startTime, entryDate);
        OffsetDateTime stop  = parseTimeArg(stopTime,  entryDate);

        if (!stop.isAfter(start)) return "Error: stop time must be after start time.";

        long durationSecs = Duration.between(start, stop).getSeconds();
        long wsId = resolveWorkspace(workspaceId);
        List<String> tagList = (tags != null && !tags.isBlank()) ? List.of(tags.split(",")) : List.of();

        TogglClient.TimeEntryRequest req = new TogglClient.TimeEntryRequest(
                wsId, projectId, description,
                start.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                durationSecs,
                stop.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                tagList, Boolean.TRUE.equals(billable), "toggl-mcp");

        TogglClient.TimeEntry created = toggl.createTimeEntry(wsId, req);
        return "Time entry created:\n" + formatEntry(created);
    }

    private static OffsetDateTime parseTimeArg(String value, LocalDate defaultDate) {
        try { return OffsetDateTime.parse(value); } catch (Exception ignored) {}
        try { return LocalDateTime.parse(value).atZone(ZoneId.systemDefault()).toOffsetDateTime(); } catch (Exception ignored) {}
        try {
            LocalTime lt = LocalTime.parse(value, DateTimeFormatter.ofPattern("H:mm"));
            return lt.atDate(defaultDate).atZone(ZoneId.systemDefault()).toOffsetDateTime();
        } catch (Exception ignored) {}
        throw new IllegalArgumentException("Cannot parse time '" + value + "'. Use ISO-8601 or HH:mm.");
    }

    // -------------------------------------------------------------------------
    // Report tools
    // -------------------------------------------------------------------------

    @Tool(description = """
            Returns a summary report for a Toggl workspace: total time grouped by project (or user or tag).
            Date range is mandatory. Grouping defaults to "projects".
            """)
    String summary_report(
            @ToolArg(description = "Start date in ISO-8601 format, e.g. 2024-01-01.")
            String startDate,
            @ToolArg(description = "End date in ISO-8601 format, e.g. 2024-01-31.")
            String endDate,
            @ToolArg(description = "Workspace id. Defaults to the configured workspace.", required = false)
            Long workspaceId,
            @ToolArg(description = "How to group results: \"projects\" | \"users\" | \"clients\" | \"tags\". Defaults to \"projects\".", required = false)
            String grouping) {

        long wsId = resolveWorkspace(workspaceId);
        String grp = (grouping != null && !grouping.isBlank()) ? grouping : "projects";

        TogglReportsClient.ReportRequest req = new TogglReportsClient.ReportRequest(
                startDate, endDate, null, null, null, null, grp, null);

        TogglReportsClient.SummaryReport report = reports.getSummaryReport(wsId, req);

        long total = report.totalGrandSeconds();
        StringBuilder sb = new StringBuilder();
        sb.append("Summary report (").append(startDate).append(" to ").append(endDate).append(")\n");
        sb.append("Grouped by: ").append(grp).append("\n");
        sb.append("Total: ").append(formatDuration(total)).append("\n\n");

        if (report.groups() != null) {
            for (TogglReportsClient.SummaryGroup g : report.groups()) {
                sb.append("Group ").append(g.id()).append(": ");
                if (g.subGroups() != null) {
                    for (TogglReportsClient.SummarySubGroup sg : g.subGroups()) {
                        sb.append("\n  - ")
                          .append(sg.title() != null ? sg.title() : "(no name)")
                          .append(": ").append(formatDuration(sg.seconds()));
                    }
                }
                sb.append("\n");
            }
        }
        return sb.toString();
    }

    @Tool(description = """
            Returns a detailed (paginated) report of individual time entries for a Toggl workspace.
            Returns up to 50 entries per page. Use pageNumber to paginate.
            """)
    String detailed_report(
            @ToolArg(description = "Start date in ISO-8601 format, e.g. 2024-01-01.")
            String startDate,
            @ToolArg(description = "End date in ISO-8601 format, e.g. 2024-01-31.")
            String endDate,
            @ToolArg(description = "Workspace id. Defaults to the configured workspace.", required = false)
            Long workspaceId,
            @ToolArg(description = "Page number (1-based). Defaults to 1.", required = false)
            Integer pageNumber) {

        long wsId = resolveWorkspace(workspaceId);
        int page = (pageNumber != null && pageNumber > 0) ? pageNumber : 1;

        TogglReportsClient.ReportRequest req = new TogglReportsClient.ReportRequest(
                startDate, endDate, null, null, null, null, null, page);

        List<TogglReportsClient.DetailedEntry> entries = reports.getDetailedReport(wsId, req);

        StringBuilder sb = new StringBuilder();
        sb.append("Detailed report (").append(startDate).append(" to ").append(endDate)
          .append(") — page ").append(page).append("\n");
        sb.append("Entries on this page: ").append(entries == null ? 0 : entries.size()).append("\n\n");

        if (entries != null) {
            for (TogglReportsClient.DetailedEntry e : entries) {
                sb.append("[").append(e.id()).append("] ")
                  .append(e.description() != null ? e.description() : "(no description)")
                  .append("\n  Project: ").append(e.project() != null ? e.project() : "none")
                  .append(" | Client: ").append(e.client() != null ? e.client() : "none")
                  .append("\n  Start: ").append(e.start())
                  .append(" | Duration: ").append(formatDuration(e.duration()))
                  .append("\n  Tags: ").append(e.tags() != null ? String.join(", ", e.tags()) : "none")
                  .append("\n---\n");
            }
        }
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Internal formatting
    // -------------------------------------------------------------------------

    private String formatEntry(TogglClient.TimeEntry e) {
        return String.format(
                "ID: %d\nDescription: %s\nStart: %s\nStop: %s\nDuration: %s\nProject ID: %s\nTags: %s\nBillable: %s",
                e.id(),
                e.description() != null ? e.description() : "(none)",
                e.start(),
                e.stop() != null ? e.stop() : "running",
                formatDuration(e.duration()),
                e.projectId() != null ? e.projectId().toString() : "none",
                e.tags() != null ? String.join(", ", e.tags()) : "none",
                e.billable());
    }
}
