# Toggl MCP Server

A Quarkus-based MCP server that connects Claude Code (or Claude Desktop) to your Toggl
Track account.

## Tools exposed

| Tool                | Description                            |
| ------------------- | -------------------------------------- |
| `get_current_timer` | Show the currently running time entry  |
| `list_time_entries` | List entries in a date range           |
| `start_timer`       | Start a new running entry              |
| `stop_timer`        | Stop the running entry                 |
| `delete_time_entry` | Delete an entry by id                  |
| `list_projects`     | List projects in a workspace           |
| `summary_report`    | Total time grouped by project/user/tag |
| `detailed_report`   | Paginated individual entries           |

## Requirements

- Java 21+
- Maven 3.9+
- A Toggl Track account and API token (Settings > Profile in the Toggl web app)

## Build

```bash
cd toggl-mcp
mvn package -q
```

This produces `target/toggl-mcp-1.0.0-SNAPSHOT-runner.jar`.

## Configure Claude Code

Add the following block to your Claude Code MCP config. The config file location is:

- macOS/Linux: `~/.claude/mcp.json` (or merge into your existing
  `claude_desktop_config.json`)
- Windows: `%APPDATA%\Claude\mcp.json`

```json
{
  "mcpServers": {
    "toggl": {
      "command": "java",
      "args": ["-jar", "/absolute/path/to/toggl-mcp-1.0.0-SNAPSHOT-runner.jar"],
      "env": {
        "TOGGL_API_TOKEN": "your_toggl_api_token_here",
        "TOGGL_WORKSPACE_ID": "your_workspace_id_here"
      }
    }
  }
}
```

The workspace id is optional — if omitted the server fetches it from your profile on first
call.

## Test with MCP Inspector

```bash
npx @modelcontextprotocol/inspector java -jar target/toggl-mcp-1.0.0-SNAPSHOT-runner.jar
```

Set `TOGGL_API_TOKEN` in your shell before running.

## Usage examples in Claude

Once connected you can ask Claude things like:

- "Start a timer on the Lunatech project for daily standup"
- "What have I tracked today?"
- "Give me a summary report for last week grouped by project"
- "Stop my current timer"
- "Show me the detailed report for May 2024"
