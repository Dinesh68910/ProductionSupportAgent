<#
.SYNOPSIS
  Step 1.3: calls the chat model and the embedding model directly over HTTP.
.DESCRIPTION
  Shows what LangChain4j will later do for us from Java.
.PARAMETER Question
  The text sent to the chat model.
.PARAMETER Text
  The text turned into numbers by the embedding model.
#>
param(
    [string]$Question = 'What does HTTP error 502 mean? Answer in one sentence.',
    [string]$Text = 'Payment page shows error 502'
)

$ErrorActionPreference = 'Stop'
$OllamaUrl = 'http://localhost:11434'

<# .SYNOPSIS
  Sends an object to Ollama as JSON. Returns the reply as an object. #>
function Invoke-Ollama([string]$Path, [hashtable]$Request) {
    $json = $Request | ConvertTo-Json -Depth 5
    # Sent as UTF-8 bytes, so that non-English characters also arrive correctly.
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($json)
    return Invoke-RestMethod "$OllamaUrl$Path" -Method Post -Body $bytes `
        -ContentType 'application/json; charset=utf-8' -TimeoutSec 300
}

<# .SYNOPSIS
  Asks the chat model a question. Text goes in, new text comes out. #>
function Get-ChatReply([string]$UserMessage) {
    return Invoke-Ollama '/api/chat' @{
        model    = 'qwen2.5:3b'
        stream   = $false
        options  = @{ temperature = 0 }   # 0 = pick the most likely token each time
        messages = @(
            @{ role = 'system'; content = 'You are a helpful IT support assistant.' }
            @{ role = 'user'; content = $UserMessage }
        )
    }
}

<# .SYNOPSIS
  Turns text into its embedding. Text goes in, a list of numbers comes out. #>
function Get-Embedding([string]$InputText) {
    $reply = Invoke-Ollama '/api/embed' @{ model = 'nomic-embed-text'; input = $InputText }
    # Ollama can embed several texts at once; we sent one, so take the first list.
    return $reply.embeddings[0]
}

Write-Host '--- Chat model: text in, text out ---' -ForegroundColor Cyan
$chat = Get-ChatReply $Question
Write-Host "Question : $Question"
Write-Host "Answer   : $($chat.message.content)"
Write-Host "Tokens   : $($chat.prompt_eval_count) in, $($chat.eval_count) out"

Write-Host "`n--- Embedding model: text in, numbers out ---" -ForegroundColor Cyan
$embedding = Get-Embedding $Text
Write-Host "Text     : $Text"
Write-Host "Count    : $($embedding.Count) numbers"
Write-Host "First 5  : $(($embedding | Select-Object -First 5 | ForEach-Object { [math]::Round($_, 4) }) -join ', ')"
