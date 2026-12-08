param(
    [ValidateSet('workflow', 'sequence', 'gantt')]
    [string]$Template = 'workflow',
    [Parameter(Mandatory = $true)]
    [string]$OutputDirectory,
    [uri]$Endpoint = 'http://127.0.0.1:8080/mcp',
    [switch]$SaveProject
)

$ErrorActionPreference = 'Stop'
if (-not [IO.Path]::IsPathRooted($OutputDirectory)) { throw 'OutputDirectory must be absolute.' }
$examplePath = Join-Path $PSScriptRoot "documentation-$Template.json"
$spec = Get-Content -Raw -LiteralPath $examplePath -Encoding UTF8 | ConvertFrom-Json
$suffix = [DateTime]::Now.ToString('yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$spec.name = "$($spec.name) $suffix"
$spec.output = Join-Path $OutputDirectory "$Template-$suffix.png"
$headers = @{ Accept = 'application/json, text/event-stream' }
$requestId = 0

function Invoke-McpRequest {
    param([string]$Method, [hashtable]$Params)
    $script:requestId++
    $request = @{ jsonrpc = '2.0'; id = $script:requestId; method = $Method; params = $Params }
    $body = [Text.Encoding]::UTF8.GetBytes(($request | ConvertTo-Json -Depth 20 -Compress))
    $response = Invoke-RestMethod -Uri $Endpoint -Method Post -Headers $headers -ContentType 'application/json; charset=utf-8' -Body $body -TimeoutSec 60
    if ($response.error) { throw ($response.error | ConvertTo-Json -Compress) }
    if ($response.id -ne $script:requestId) { throw 'Unexpected JSON-RPC response ID.' }
    return $response.result
}

function Invoke-McpTool {
    param([string]$Name, [hashtable]$Arguments)
    $result = Invoke-McpRequest 'tools/call' @{ name = $Name; arguments = $Arguments }
    $message = ($result.content | ForEach-Object { $_.text }) -join [Environment]::NewLine
    if ($result.isError) { throw "$Name failed: $message" }
    Write-Output $message
}

$connection = Invoke-McpRequest 'initialize' @{
    protocolVersion = '2025-06-18'
    capabilities = @{}
    clientInfo = @{ name = 'documentation-example'; version = '0.2.0' }
}
$headers['MCP-Protocol-Version'] = $connection.protocolVersion
$notification = [Text.Encoding]::UTF8.GetBytes('{"jsonrpc":"2.0","method":"notifications/initialized"}')
Invoke-WebRequest -Uri $Endpoint -Method Post -Headers $headers -ContentType 'application/json' -Body $notification -TimeoutSec 15 -UseBasicParsing | Out-Null
Invoke-McpTool 'createDocumentationDiagram' @{ spec = $spec }
if ($SaveProject) {
    Invoke-McpTool 'saveDocumentationProject' @{ path = (Join-Path $OutputDirectory "project-$suffix.vpp") }
}
