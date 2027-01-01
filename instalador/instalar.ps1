# Instalador do NãoToque (pelo cabo USB).
#
# Verifica se o app já está no celular conectado:
#   - não instalado ............ instala;
#   - instalado e desatualizado  atualiza (mantém a senha e as configurações);
#   - instalado e igual ........ não faz nada.
#
# Uso: dê dois cliques em "Instalar NaoToque.bat" na pasta do projeto.
#   -NaoPerguntar  executa sem pausas nem perguntas (para automação).

param([switch]$NaoPerguntar)

$ErrorActionPreference = 'Stop'
$Pacote = 'br.com.naotoque'
$Raiz = Split-Path -Parent $PSScriptRoot
$Apk = Join-Path $Raiz 'NaoToque.apk'
$VersaoJson = Join-Path $PSScriptRoot 'versao.json'

function Write-Passo($texto) { Write-Host "`n> $texto" -ForegroundColor Cyan }
function Write-Ok($texto) { Write-Host $texto -ForegroundColor Green }
function Write-Aviso($texto) { Write-Host $texto -ForegroundColor Yellow }

function Exit-Instalador([int]$codigo) {
    if (-not $NaoPerguntar) {
        Write-Host ''
        Read-Host 'Pressione Enter para fechar' | Out-Null
    }
    exit $codigo
}

function Find-Adb {
    $candidatos = @(
        (Join-Path $PSScriptRoot 'adb\adb.exe'),
        $(if ($env:ANDROID_HOME) { Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe' }),
        $(if ($env:ANDROID_SDK_ROOT) { Join-Path $env:ANDROID_SDK_ROOT 'platform-tools\adb.exe' }),
        (Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe')
    ) | Where-Object { $_ -and (Test-Path $_) }
    if ($candidatos) { return @($candidatos)[0] }
    $noPath = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($noPath) { return $noPath.Source }
    return $null
}

# Executa o adb e devolve a saída (normal + erros) como texto, sem depender do console.
function Invoke-Adb([string]$argumentos) {
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $script:Adb
    $psi.Arguments = $argumentos
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $p = [System.Diagnostics.Process]::Start($psi)
    $erroTask = $p.StandardError.ReadToEndAsync()
    $saida = $p.StandardOutput.ReadToEnd()
    $p.WaitForExit()
    return [pscustomobject]@{
        Codigo = $p.ExitCode
        Texto  = ($saida + "`n" + $erroTask.Result).Trim()
    }
}

function Get-Aparelhos {
    $linhas = (Invoke-Adb 'devices').Texto -split "`r?`n" |
        Where-Object { $_ -match '^\S+\s+(device|unauthorized|offline)\s*$' }
    foreach ($l in $linhas) {
        $partes = $l -split '\s+'
        [pscustomobject]@{ Serie = $partes[0]; Estado = $partes[1] }
    }
}

# ---------------------------------------------------------------- preparação

Write-Host '=== Instalador do NaoToque ===' -ForegroundColor White

if (-not (Test-Path $Apk)) {
    Write-Aviso "Não encontrei o arquivo do aplicativo: $Apk"
    Exit-Instalador 1
}
$script:Adb = Find-Adb
if (-not $script:Adb) {
    Write-Aviso 'Não encontrei o programa "adb" (pasta instalador\adb).'
    Exit-Instalador 1
}

# Versão do APK que está na pasta
$versaoApk = $null
$nomeApk = '?'
if (Test-Path $VersaoJson) {
    $meta = (Get-Content $VersaoJson -Raw | ConvertFrom-Json).elements[0]
    $versaoApk = [int]$meta.versionCode
    $nomeApk = $meta.versionName
}
Write-Host "Aplicativo na pasta: versão $nomeApk (código $versaoApk)"

# ---------------------------------------------------------------- celular

Write-Passo 'Procurando o celular...'
Invoke-Adb 'start-server' | Out-Null
$aparelho = $null
while ($true) {
    $aparelhos = @(Get-Aparelhos)
    $prontos = @($aparelhos | Where-Object { $_.Estado -eq 'device' })
    if ($prontos.Count -ge 1) {
        $aparelho = $prontos[0].Serie
        if ($prontos.Count -gt 1) {
            Write-Aviso "Há mais de um aparelho conectado; usando o primeiro ($aparelho)."
        }
        break
    }
    if ($aparelhos | Where-Object { $_.Estado -eq 'unauthorized' }) {
        Write-Aviso 'O celular está conectado, mas falta autorizar.'
        Write-Host 'Desbloqueie a tela do celular e toque em "Permitir" no aviso "Permitir depuração USB?".'
    } else {
        Write-Aviso 'Nenhum celular com depuração USB foi encontrado.'
        Write-Host @'
No celular:
  1. Configurações > Segurança e privacidade > Bloqueador automático: desligar (Samsung).
  2. Configurações > Sobre o telefone > Informações do software: toque 7 vezes em
     "Número de compilação".
  3. Configurações > Opções do desenvolvedor: ligue "Depuração USB".
  4. Conecte o cabo USB e toque em "Permitir" no aviso que aparece no celular.
'@
    }
    if ($NaoPerguntar) { Exit-Instalador 2 }
    $r = Read-Host 'Pressione Enter para tentar de novo (ou digite S para sair)'
    if ($r -match '^[sS]') { exit 2 }
}
$modelo = (Invoke-Adb "-s $aparelho shell getprop ro.product.model").Texto
Write-Ok "Celular encontrado: $modelo"

# ---------------------------------------------------------------- já está instalado?

Write-Passo 'Verificando se o NaoToque já está instalado...'
$info = (Invoke-Adb "-s $aparelho shell dumpsys package $Pacote").Texto
$instalado = $info -match 'versionCode=(\d+)'
$versaoCel = if ($instalado) { [int]$Matches[1] } else { $null }
$nomeCel = if ($info -match 'versionName=(\S+)') { $Matches[1] } else { '?' }

$acao = 'instalar'
if ($instalado) {
    Write-Host "No celular: versão $nomeCel (código $versaoCel)"
    if ($null -ne $versaoApk -and $versaoCel -gt $versaoApk) {
        Write-Ok 'O celular já tem uma versão mais nova que a desta pasta. Nada a fazer.'
        Exit-Instalador 0
    }
    if ($null -ne $versaoApk -and $versaoCel -lt $versaoApk) {
        $acao = 'atualizar'
    } else {
        # Mesma versão: compara o conteúdo do arquivo para pegar recompilações sem mudança de número.
        $acao = 'nada'
        $caminho = (Invoke-Adb "-s $aparelho shell pm path $Pacote").Texto -split "`r?`n" |
            Where-Object { $_ -match '^package:(.+base\.apk)\s*$' } | Select-Object -First 1
        if ($caminho -match '^package:(.+)$') {
            $hashCel = ((Invoke-Adb "-s $aparelho shell sha256sum $($Matches[1].Trim())").Texto -split '\s+')[0]
            $hashApk = (Get-FileHash $Apk -Algorithm SHA256).Hash
            if ($hashCel -match '^[0-9a-fA-F]{64}$' -and $hashCel -ne $hashApk) { $acao = 'atualizar' }
        }
    }
    if ($acao -eq 'nada') {
        Write-Ok 'O NaoToque já está instalado e atualizado. Nada a fazer.'
        Exit-Instalador 0
    }
} else {
    Write-Host 'O NaoToque ainda não está instalado neste celular.'
}

# ---------------------------------------------------------------- instalar / atualizar

# O adb recebe uma cópia em pasta sem acentos nem espaços.
$copia = Join-Path $env:TEMP 'NaoToque-instalar.apk'
Copy-Item $Apk $copia -Force

function Install-Apk {
    Invoke-Adb "-s $aparelho install -r `"$copia`""
}

if ($acao -eq 'atualizar') { Write-Passo "Atualizando para a versão $nomeApk..." }
else { Write-Passo "Instalando a versão $nomeApk..." }
Write-Host 'Se aparecer algum aviso na tela do celular (Play Protect), escolha instalar/permitir.'

$res = Install-Apk
if ($res.Texto -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE') {
    Write-Aviso 'O app instalado no celular foi assinado por outro computador e não pode ser atualizado por cima.'
    Write-Host 'Para continuar é preciso desinstalar o app do celular (a senha própria e as configurações serão apagadas).'
    $ok = $false
    if (-not $NaoPerguntar) { $ok = (Read-Host 'Desinstalar e instalar de novo? (S/N)') -match '^[sS]' }
    if ($ok) {
        Invoke-Adb "-s $aparelho uninstall $Pacote" | Out-Null
        $res = Install-Apk
    }
}
Remove-Item $copia -Force -ErrorAction SilentlyContinue

if ($res.Texto -match '(?m)^Success') {
    if ($acao -eq 'atualizar') { Write-Ok "Pronto: NaoToque atualizado para a versão $nomeApk." }
    else {
        Write-Ok "Pronto: NaoToque $nomeApk instalado."
        Write-Host 'Abra o app no celular e toque no aviso amarelo para ativar o serviço de acessibilidade.'
    }
    Exit-Instalador 0
}

Write-Aviso 'A instalação não foi concluída. Resposta do celular:'
Write-Host $res.Texto
if ($res.Texto -match 'VERIFICATION|Play Protect|INSTALL_FAILED_USER_RESTRICTED|CANCELED_BY_USER|INSTALL_FAILED_ABORTED') {
    Write-Host @'

O celular recusou a instalação. Confira:
  - se apareceu um aviso na tela do celular e ele foi aceito;
  - Opções do desenvolvedor > "Instalar via USB" ligado (quando existir);
  - Play Store > sua foto > Play Protect > engrenagem: pause a verificação e tente de novo.
'@
}
Exit-Instalador 1
