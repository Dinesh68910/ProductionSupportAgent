<#
.SYNOPSIS
  Task 1: checks that Java, Ollama and PostgreSQL are ready.
.PARAMETER SkipDatabase
  Leaves out the PostgreSQL login check, which asks for a password.
#>
param([switch]$SkipDatabase)

$ErrorActionPreference = 'Stop'
$OllamaUrl = 'http://localhost:11434'
$ChatModel = 'qwen2.5:3b'
$EmbeddingModel = 'nomic-embed-text'
$Psql = 'C:\Program Files\PostgreSQL\16\bin\psql.exe'

<#
.SYNOPSIS
  Runs one check and prints OK or FAIL. Returns $true or $false.
.DESCRIPTION
  A check signals failure by throwing, so one failure does not stop the others.
#>
function Invoke-Check([string]$Name, [scriptblock]$Check) {
    try {
        $detail = & $Check
        Write-Host "[OK]   ${Name}: $detail" -ForegroundColor Green
        return $true
    } catch {
        Write-Host "[FAIL] ${Name}: $($_.Exception.Message)" -ForegroundColor Red
        return $false
    }
}

<# .SYNOPSIS
  Checks that Java 17 or newer is on the PATH. Returns the version text. #>
function Test-Java {
    # "java --version" writes to standard output; "java -version" uses stderr.
    $line = (& java --version | Select-Object -First 1)
    if ($line -notmatch '\s(\d+)') { throw "Cannot read the version from: $line" }
    if ([int]$Matches[1] -lt 17) { throw "Java 17+ is needed, found: $line" }
    return $line
}

<# .SYNOPSIS
  Checks that Ollama is running and both models are downloaded. #>
function Test-OllamaModels {
    $names = (Invoke-RestMethod "$OllamaUrl/api/tags" -TimeoutSec 10).models.name
    foreach ($model in $ChatModel, $EmbeddingModel) {
        if (-not ($names -like "$model*")) { throw "Model missing. Run: ollama pull $model" }
    }
    return "$ChatModel and $EmbeddingModel are installed"
}

<# .SYNOPSIS
  Sends one prompt to the chat model. Returns the answer, tokens and time. #>
function Test-OllamaChat {
    $body = @{
        model    = $ChatModel
        stream   = $false   # wait for the whole answer instead of word by word
        messages = @(@{ role = 'user'; content = 'Say hello' })
    } | ConvertTo-Json -Depth 5

    # The first call can be slow, because Ollama loads the model into memory.
    $reply = Invoke-RestMethod "$OllamaUrl/api/chat" -Method Post -Body $body `
        -ContentType 'application/json' -TimeoutSec 300
    if (-not $reply.message.content) { throw 'The model returned an empty answer' }

    $seconds = [math]::Round($reply.total_duration / 1e9, 1)   # nanoseconds
    return "'$($reply.message.content)' " +
        "($($reply.prompt_eval_count) tokens in, $($reply.eval_count) tokens out, $seconds s)"
}

<# .SYNOPSIS
  Logs in to the support_agent database and reports whether the optional pgvector is on.
  One query does both, so psql asks for the password only once. #>
function Test-DatabaseLogin {
    $result = & $Psql -h localhost -U support_agent -d support_agent -tA `
        -c "SELECT current_user || ', pgvector ' || coalesce((SELECT extversion FROM pg_extension WHERE extname = 'vector'), 'not installed (optional)')"
    if ($LASTEXITCODE -ne 0) { throw 'Login failed. Run scripts\01-create-database.sql first' }
    return $result
}

$results = @(
    Invoke-Check 'Java' { Test-Java }
    Invoke-Check 'Ollama models' { Test-OllamaModels }
    Invoke-Check 'Ollama chat' { Test-OllamaChat }
    if (-not $SkipDatabase) { Invoke-Check 'PostgreSQL login' { Test-DatabaseLogin } }
)
if ($SkipDatabase) { Write-Host '[SKIP] PostgreSQL login' -ForegroundColor Yellow }

if ($results -contains $false) { exit 1 }
