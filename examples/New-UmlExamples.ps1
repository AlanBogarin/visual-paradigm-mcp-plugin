param(
    [Parameter(Mandatory)][string]$OutputDirectory,
    [uri]$Endpoint = 'http://127.0.0.1:8080/mcp',
    [string[]]$Templates,
    [string]$NamePrefix = ('Reference ' + (Get-Date -Format 'yyyyMMdd-HHmmss')),
    [switch]$SaveProject
)

$ErrorActionPreference = 'Stop'
if (-not [IO.Path]::IsPathRooted($OutputDirectory)) { throw 'OutputDirectory must be absolute.' }
$outputRoot = [IO.Path]::GetFullPath($OutputDirectory)
if (Test-Path -LiteralPath $outputRoot) { throw 'Choose a new output directory for each run.' }
$headers = @{ Accept = 'application/json, text/event-stream' }
$requestId = 0
function Invoke-UmlRpc {
    param([string]$Method, [hashtable]$Params)
    $script:requestId++
    $body = @{ jsonrpc = '2.0'; id = $script:requestId; method = $Method; params = $Params } | ConvertTo-Json -Depth 80 -Compress
    $reply = Invoke-RestMethod -Uri $Endpoint -Method Post -Headers $headers -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($body)) -TimeoutSec 120
    if ($reply.error) { throw ($reply.error | ConvertTo-Json -Compress) }
    if ($reply.id -ne $script:requestId) { throw 'Unexpected JSON-RPC response ID.' }
    return $reply.result
}
function Invoke-UmlTool {
    param([string]$Name, [hashtable]$Arguments)
    $reply = Invoke-UmlRpc 'tools/call' @{ name = $Name; arguments = $Arguments }
    $text = ($reply.content | ForEach-Object { $_.text }) -join "`n"
    if ($reply.isError) { throw "$Name failed: $text" }
    return $text | ConvertFrom-Json -Depth 80
}
function Write-UmlJson {
    param($Value, [string]$Path)
    [IO.File]::WriteAllText($Path, ($Value | ConvertTo-Json -Depth 80) + "`n", [Text.UTF8Encoding]::new($false))
}

$initialization = Invoke-UmlRpc 'initialize' @{ protocolVersion = '2025-06-18'; capabilities = @{}; clientInfo = @{ name = 'reference-uml-validation'; version = '1.0' } }
$headers['MCP-Protocol-Version'] = $initialization.protocolVersion
$catalog = Invoke-UmlRpc 'tools/list' @{}
foreach ($tool in @('createClassDiagram', 'createActivityDiagram', 'createSequenceDiagram', 'createUseCaseModel', 'readUmlDiagram', 'getUseCaseSpecification')) {
    if ($tool -notin $catalog.tools.name) { throw "Updated plugin required; missing $tool. Restart Visual Paradigm after installing version 0.3.0+." }
}
New-Item -ItemType Directory -Path $outputRoot | Out-Null
$files = @(Get-ChildItem (Join-Path $PSScriptRoot 'uml') -Filter '*.json' | Sort-Object Name)
if ($Templates) { $files = @($files | Where-Object { $_.BaseName -in $Templates }) }
if ($files.Count -eq 0) { throw 'No matching templates.' }
$results = @()
$figures = @()
foreach ($file in $files) {
    $example = Get-Content -LiteralPath $file.FullName -Raw -Encoding UTF8 | ConvertFrom-Json -AsHashtable -Depth 80
    $spec = $example.spec
    $originalName = $spec.name
    $spec.title = $originalName
    $spec.name = "$NamePrefix - $originalName"
    $spec.output = Join-Path $outputRoot ($file.BaseName + '.png')
    $result = Invoke-UmlTool $example.tool @{ spec = $spec }
    $readback = Invoke-UmlTool 'readUmlDiagram' @{ diagramName = $spec.name }
    $models = @{}
    foreach ($model in $readback.models) {
        if ($model.logicalId) { $models[$model.logicalId] = $model }
    }
    foreach ($node in $spec.nodes) {
        if (-not $models.ContainsKey($node.id)) { throw "Native node not found after creation: $($node.id)" }
        if ($models[$node.id].modelType -in @('Rectangle', 'Text')) { throw 'Native UML validation found a presentation-only rectangle.' }
        if ($node.kind -eq 'class') {
            if (@($models[$node.id].attributes).Count -ne @($node.attributes).Count -or @($models[$node.id].operations).Count -ne @($node.operations).Count) {
                throw "Native class members differ: $($node.id)"
            }
            foreach ($attribute in $node.attributes) {
                $actual = @($models[$node.id].attributes | Where-Object { $_.name -eq $attribute.name })
                if ($actual.Count -ne 1 -or $actual[0].type -ne $attribute.type) { throw "Native attribute differs: $($attribute.name)" }
            }
            foreach ($operation in $node.operations) {
                $actual = @($models[$node.id].operations | Where-Object { $_.name -eq $operation.name })
                if ($actual.Count -ne 1 -or $actual[0].returnType -ne $operation.returnType -or @($actual[0].parameters).Count -ne @($operation.parameters).Count) { throw "Native operation differs: $($operation.name)" }
                for ($index = 0; $index -lt @($operation.parameters).Count; $index++) {
                    if ($actual[0].parameters[$index].name -ne $operation.parameters[$index].name -or $actual[0].parameters[$index].type -ne $operation.parameters[$index].type) { throw 'Native operation parameter differs.' }
                }
            }
        }
    }
    foreach ($edge in $spec.edges) {
        if (-not $models.ContainsKey($edge.id)) { throw "Native relationship not found: $($edge.id)" }
        $nativeEdge = $models[$edge.id]
        $fromId = if ($edge.kind -in @('extend', 'generalization')) { $edge.to } else { $edge.from }
        $toId = if ($edge.kind -in @('extend', 'generalization')) { $edge.from } else { $edge.to }
        if ($nativeEdge.fromId -ne $models[$fromId].id -or $nativeEdge.toId -ne $models[$toId].id) {
            throw "Native relationship endpoints differ: $($edge.id)"
        }
        if ($edge.ContainsKey('sourceMultiplicity') -and $nativeEdge.sourceMultiplicity -ne $edge.sourceMultiplicity) { throw 'Source multiplicity differs.' }
        if ($edge.ContainsKey('targetMultiplicity') -and $nativeEdge.targetMultiplicity -ne $edge.targetMultiplicity) { throw 'Target multiplicity differs.' }
        if ($edge.kind -eq 'controlFlow' -and $edge.ContainsKey('guard') -and $nativeEdge.guard -ne $edge.guard) { throw 'Native guard differs.' }
        if ($example.tool -eq 'createSequenceDiagram' -and $nativeEdge.sequenceNumber -ne $edge.number) { throw 'Native sequence number differs.' }
        if ($example.tool -eq 'createSequenceDiagram') {
            if ($edge.kind -eq 'async' -and -not $nativeEdge.asynchronous) { throw 'Native asynchronous message flag differs.' }
            if ($edge.kind -eq 'create' -and $nativeEdge.messageType -ne 2) { throw 'Native create-message type differs.' }
            if ($edge.kind -eq 'reply' -and $nativeEdge.actionType -ne 'ActionTypeReturn') { throw 'Native reply action differs.' }
            if ($edge.kind -eq 'delete' -and $nativeEdge.actionType -ne 'ActionTypeDestroy') { throw 'Native destruction action differs.' }
            if ($edge.kind -eq 'delete' -and $models[$edge.to].modelType -eq 'InteractionLifeLine' -and -not $models[$edge.to].stopped) { throw 'Destroyed native lifeline was not marked stopped.' }
        }
    }
    if ($spec.ContainsKey('partitions')) {
        $nativeLanes = @($readback.models | Where-Object { $_.modelType -eq 'ActivitySwimlane2' })
        if ($nativeLanes.Count -ne 1 -or @($nativeLanes[0].partitions).Count -ne $spec.partitions.Count) { throw 'Native partitions differ.' }
        foreach ($partition in $spec.partitions) {
            $actual = @($nativeLanes[0].partitions | Where-Object { $_.name -eq $partition.name })
            foreach ($node in @($spec.nodes | Where-Object { $_.partitionId -eq $partition.id })) {
                if ($models[$node.id].id -notin $actual[0].memberIds) { throw 'Native partition membership differs.' }
            }
        }
    }
    Write-UmlJson $spec (Join-Path $outputRoot ($file.BaseName + '.input.json'))
    Write-UmlJson $readback (Join-Path $outputRoot ($file.BaseName + '.native.json'))
    $results += @{ template = $file.BaseName; result = $result; nativeValidation = 'passed' }
    $title = [Net.WebUtility]::HtmlEncode($originalName)
    $figures += "<article id='$($file.BaseName)'><h2>$title</h2><p>Modelo UML nativo verificado. Fuente: plantilla $($file.BaseName).</p><a href='$($file.BaseName).png'><img src='$($file.BaseName).png' alt='$title' loading='lazy'></a><p><a href='$($file.BaseName).input.json'>Entrada</a> · <a href='$($file.BaseName).native.json'>Lectura del modelo nativo</a></p></article>"
    if ($spec.ContainsKey('specifications')) {
        foreach ($narrative in $spec.specifications) {
            $stored = Invoke-UmlTool 'getUseCaseSpecification' @{ diagramName = $spec.name; useCaseId = $narrative.useCaseId }
            Write-UmlJson $stored (Join-Path $outputRoot ($file.BaseName + '.specification.json'))
            $caseName = ($spec.nodes | Where-Object { $_.id -eq $narrative.useCaseId }).name
            $lines = @("# Caso de uso: $caseName", '', '## 1. Nombre del caso de uso', '', $caseName, '', '## 2. Descripción básica', '', $stored.description,
                '', '## 3. Actores relacionados', '') + @($stored.actors | ForEach-Object { "- $_" }) + @('', '## 4. Precondición', '') + @($stored.preconditions | ForEach-Object { "- $_" }) + @('', '## 5. Flujo de eventos', '')
            foreach ($flow in $stored.basicFlows) {
                $lines += @("### $($flow.id). $($flow.name)", '')
                $lines += @($flow.steps | ForEach-Object { "$($_.id.Split('.')[-1]). $($_.text)" })
                $lines += ''
            }
            $lines += @('### Flujos alternativos', '')
            foreach ($alternate in $stored.alternativeFlows) {
                $lines += @("#### $($alternate.id): $($alternate.name)", '', "Origen: $($alternate.originStepIds -join ', ') $($alternate.originPhase)", '')
                $lines += @($alternate.steps | ForEach-Object { "- $_" })
                $lines += @('', "Salida: $($alternate.outcome) $($alternate.returnStepId)", '')
            }
            $outcomeLabels = @{
                'create-success' = 'Si se registra un nuevo banco exitosamente'
                'update-success' = 'Si se modifica un banco exitosamente'
                'delete-success' = 'Si se elimina un banco exitosamente'
                'query' = 'Si solamente se realiza una consulta'
                'failure-or-cancel' = 'Si una operación falla o es cancelada'
            }
            $lines += @('## 6. Postcondición', '') + @($stored.postconditions | ForEach-Object { "- **$($outcomeLabels[$_.outcome]):** $($_.text)" })
            $lines += @('', '## 7. Descripción de las tablas', '') + @($stored.tables | ForEach-Object { "- **$($_.name):** $($_.purpose)" })
            $lines += @('', '## 8. Interfaz gráfica de usuario', '')
            foreach ($screen in $stored.interfaces) {
                $lines += @("### $($screen.name)", '', "Campos: $($screen.fields -join ', ')", '', "Controles: $($screen.controls -join ', ')", '', "Referencia visual: $($screen.reference)", '')
            }
            [IO.File]::WriteAllText((Join-Path $outputRoot ($file.BaseName + '.md')), ($lines -join "`n") + "`n", [Text.UTF8Encoding]::new($false))
        }
    }
    Write-Host "Created and verified: $($file.BaseName)"
}
$manifest = @{ server = $initialization.serverInfo; examples = $results }
if ($SaveProject) { $manifest.project = Invoke-UmlTool 'saveDocumentationProject' @{ path = (Join-Path $outputRoot 'reference-examples.vpp') } }
Write-UmlJson $manifest (Join-Path $outputRoot 'manifest.json')
$gallery = @"
<!doctype html><html lang="es"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Ejemplos UML verificados</title>
<style>body{font:16px system-ui;margin:0;background:#edf0f4;color:#18212c}header{padding:32px;max-width:1400px;margin:auto}main{max-width:1600px;margin:auto}article{background:white;border:1px solid #cdd4df;border-radius:12px;margin:20px;padding:24px}img{width:100%;height:auto;display:block}a{color:#184d9d}h2{font-size:22px}</style>
<header><h1>Ejemplos UML verificados</h1><p>Casos de uso, actividades, secuencias y clases. Abrir cada imagen permite revisar el texto a resolución completa.</p><p><a href="manifest.json">Resultados de creación y verificación</a> · <a href="usecase-banks.md">Especificación de Bancos</a></p></header><main>$($figures -join "`n")</main></html>
"@
[IO.File]::WriteAllText((Join-Path $outputRoot 'index.html'), $gallery, [Text.UTF8Encoding]::new($false))
Write-Output "Verified examples: $outputRoot"
