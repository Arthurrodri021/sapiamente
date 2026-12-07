---
description: Sobe o projeto local (backend Spring Boot + frontend Angular) abrindo duas janelas do PowerShell.
---

# Skill: Run — Plataforma de Simulados

## O que faz

Inicia o ambiente de desenvolvimento completo de forma confiável:

1. **Mata** os processos que ocupam as portas do backend (8080) e do frontend (4200).
2. **Entra** no diretório de cada stack usando caminhos sempre entre aspas (o caminho do projeto tem espaço).
3. **Sobe** cada serviço em **sua própria** janela do PowerShell.
4. **Faz polling** dos health endpoints e **reporta** quais serviços realmente subiram.

| Serviço   | Porta | Comando             | Health check para polling                |
|-----------|-------|---------------------|------------------------------------------|
| Backend   | 8080  | `mvn spring-boot:run` | `http://localhost:8080/actuator/health` → `{"status":"UP"}` |
| Frontend  | 4200  | `npx ng serve`        | `http://localhost:4200` → HTTP 200       |
| Swagger   | 8080  | (via backend)         | `http://localhost:8080/swagger-ui.html`  |

Cada stack tem **exatamente uma janela** — nunca abrir uma segunda janela para a mesma stack.

---

## Pré-requisitos

- Java 21 e Maven na `PATH` (`mvn -v` responde)
- Node.js + npm na `PATH` (`node -v` responde)
- `backend/.env` preenchido (`DATASOURCE_URL`, `DATASOURCE_USERNAME`, `DATASOURCE_PASSWORD`, `JWT_SECRET`) — o backend não sobe sem ele
- PostgreSQL (Neon) acessível

---

## Passo 1 — Liberar as portas (preflight)

Sempre rodar **antes** de subir, para evitar conflito de porta (exit code 58 / "address already in use").

```powershell
foreach ($port in 8080, 4200) {
  $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
  foreach ($procId in ($conns.OwningProcess | Sort-Object -Unique)) {
    Write-Host "Matando processo $procId na porta $port"
    Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
  }
}
```

---

## Passo 2 — Subir cada serviço em sua própria janela

`-WorkingDirectory` recebe o caminho **entre aspas** (há espaço em "projeto Answer") e garante que o comando roda dentro da pasta certa.

```powershell
# Backend (janela 1)
Start-Process powershell -WorkingDirectory "C:\Users\arthu\projeto Answer\backend" -ArgumentList '-NoExit', '-Command', 'mvn spring-boot:run'

# Frontend (janela 2)
Start-Process powershell -WorkingDirectory "C:\Users\arthu\projeto Answer\frontend" -ArgumentList '-NoExit', '-Command', 'npx ng serve'
```

---

## Passo 3 — Polling dos health endpoints e relatório

Não assumir sucesso pelo comando de launch. Fazer polling até cada serviço responder (ou estourar o timeout) e então reportar o status real.

```powershell
function Wait-Service {
  param([string]$Name, [string]$Url, [int]$TimeoutSec = 120)
  $deadline = (Get-Date).AddSeconds($TimeoutSec)
  while ((Get-Date) -lt $deadline) {
    try {
      $r = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 5
      if ($r.StatusCode -eq 200) { Write-Host "[UP]   $Name -> $Url"; return $true }
    } catch { Start-Sleep -Seconds 2 }
  }
  Write-Host "[DOWN] $Name nao respondeu em ${TimeoutSec}s -> $Url"
  return $false
}

$backendOk  = Wait-Service -Name "Backend"  -Url "http://localhost:8080/actuator/health" -TimeoutSec 120
$frontendOk = Wait-Service -Name "Frontend" -Url "http://localhost:4200" -TimeoutSec 120

Write-Host ""
Write-Host "===== Status do ambiente ====="
Write-Host ("Backend  (8080): " + $(if ($backendOk)  { "UP" } else { "DOWN" }))
Write-Host ("Frontend (4200): " + $(if ($frontendOk) { "UP" } else { "DOWN" }))
```

> Sinais nas janelas (confirmação visual):
> - Backend pronto: `Started [MainClass] in X.XXX seconds`
> - Frontend pronto: `Application bundle generation complete`
> - O Angular pode levar 30–60s na primeira compilação; o backend aplica migrations Flyway ao subir.

---

## Regras de gerenciamento de terminais

- **Uma janela por stack, sempre.** Nunca abrir uma terceira janela para repetir um comando.
- **Reexecutar na mesma janela:** envie `cls` para limpar e depois o comando novo — não abre janela nova.
- **Falhas repetidas:** se o mesmo comando falhar 5 vezes seguidas na mesma janela, feche-a e abra outra para aquela stack.
- **Antes de subir, sempre rodar o Passo 1** para liberar as portas.

---

## Observações

- Caminhos com espaço **sempre entre aspas** (`"C:\Users\arthu\projeto Answer\..."`).
- O `/actuator/health` está exposto e retorna `{"status":"UP"}` sem autenticação — ideal para polling.
- Login de teste: cadastre um usuário via `POST /api/auth/register` ou pela tela de cadastro.
