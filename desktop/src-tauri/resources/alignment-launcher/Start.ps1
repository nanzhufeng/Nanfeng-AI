param([string]$Root='', [ValidateRange(0,65535)][int]$DebugPort=0, [switch]$PassThru, [switch]$Hidden, [switch]$UseImmutableRunner, [string]$ImmutableOutputRoot='', [string]$DevelopmentDesktop='')
$ErrorActionPreference='Stop'
# Child-process module isolation; no user/system environment is modified.
$env:PSModulePath=[IO.Path]::Combine($PSHOME,'Modules')
try {
    $pwsh=Get-Command pwsh.exe -ErrorAction SilentlyContinue
    if (!$pwsh) { throw '独立验收入口需要 PowerShell 7；请安装后重试。日常版未被修改。' }
    $startupScript=Join-Path $PSScriptRoot 'scripts\start-windows-acceptance.ps1'
    $stateDirectoryName='NanfengAI-Windows-Alignment-Acceptance'
    if ($DevelopmentDesktop) {
        $desktop=[IO.Path]::GetFullPath($DevelopmentDesktop)
        $canonicalEntry=[IO.Path]::GetFullPath((Join-Path $desktop 'src-tauri/resources/alignment-launcher/Start.ps1'))
        if ($canonicalEntry -ine [IO.Path]::GetFullPath($PSCommandPath)) {throw '开发候选启动入口位置无效；原数据保留。'}
        $candidateRoot=Join-Path $desktop 'output/windows-acceptance-release'
        $receipt=Get-Content -LiteralPath (Join-Path $candidateRoot 'current.json') -Raw -Encoding UTF8 | ConvertFrom-Json
        if ($receipt.sha256 -cnotmatch '^[A-F0-9]{64}$' -or $receipt.buildProfile -cne 'release') {throw '开发候选收据构建类型无效。'}
        $exe=[IO.Path]::GetFullPath([string]$receipt.executable)
        $canonicalExecutable=[IO.Path]::GetFullPath((Join-Path (Join-Path $candidateRoot $receipt.sha256) 'NanfengAI-Windows-Acceptance.exe'))
        if ($exe -ine $canonicalExecutable) {throw '开发候选程序与收据路径不一致；未启动程序。'}
        $startupScript=Join-Path $desktop 'scripts/start-windows-acceptance.ps1'
        $stateDirectoryName='NanfengAI-Windows-Development-Acceptance'
        $UseImmutableRunner=$true
        $ImmutableOutputRoot=Join-Path $desktop 'output'
    } else {
        $install=Split-Path -Parent $PSScriptRoot
        $exe=Join-Path $install 'nanfeng-ai-desktop-spike.exe'
        $receipt=Get-Content -LiteralPath (Join-Path $PSScriptRoot 'executable.json') -Raw | ConvertFrom-Json
    }
    if ($receipt.identifier -ne 'com.nanzhufeng.ai.desktop.windowsacceptance' -or
        $receipt.sha256 -notmatch '^[A-F0-9]{64}$' -or
        (Get-FileHash -LiteralPath $exe -Algorithm SHA256).Hash -ne $receipt.sha256) { if ($DevelopmentDesktop) {throw '开发候选程序与收据校验失败；请重新生成开发候选。原数据保留。'}; throw '验收程序校验失败；请重新安装对应安装包。' }
    $stateDir=Join-Path $env:LOCALAPPDATA $stateDirectoryName
    $statePath=Join-Path $stateDir 'launch-root.json'
    $remember=![bool]$Root
    if (!$Root -and (Test-Path -LiteralPath $statePath -PathType Leaf)) {
        try {$saved=Get-Content -LiteralPath $statePath -Raw -Encoding UTF8 | ConvertFrom-Json} catch {throw '验收数据入口记录损坏；原数据保留。'}
        if ($saved.identifier -ne $receipt.identifier) { throw '验收数据入口身份不符；原数据保留。' }
        if ($saved.root -isnot [string] -or [string]::IsNullOrWhiteSpace($saved.root)) {throw '验收数据入口记录损坏；原数据保留。'}
        $Root=[string]$saved.root
    }
    $parent=if ($Root) {Split-Path -Parent ([IO.Path]::GetFullPath($Root))} elseif (Test-Path -LiteralPath 'D:\CodexTemp' -PathType Container) {'D:\CodexTemp'} else {[IO.Path]::GetTempPath().TrimEnd('\')}
    $launchArgs=@('-NoProfile','-File',$startupScript,'-ExecutablePath',$exe,'-RootParent',$parent,'-StartupMode','normal')
    if (!$UseImmutableRunner) {$launchArgs+='-RunInPlace'}
    if ($ImmutableOutputRoot) {
        if (!$UseImmutableRunner) {throw '固定运行目录只适用于仓库验收入口。'}
        $launchArgs+=@('-OutputRoot',[IO.Path]::GetFullPath($ImmutableOutputRoot))
    }
    if (!$Hidden) {$launchArgs+='-Visible'}
    if ($Root) {$launchArgs+=@('-Root',$Root)}
    if ($DebugPort) {$launchArgs+=@('-DebugPort',[string]$DebugPort)}
    # Consume the durable receipt without waiting for the helper's descendant process tree.
    $captureId=[guid]::NewGuid().ToString()
    $stdout=Join-Path $parent ('nanfeng-ai-alignment-launcher.'+$captureId+'.stdout.log')
    $stderr=Join-Path $parent ('nanfeng-ai-alignment-launcher.'+$captureId+'.stderr.log')
    $argumentText=($launchArgs | ForEach-Object {if ($_ -match '"') {throw '启动参数不能包含双引号。'}; '"'+([regex]::Replace([string]$_,'(\\+)$','$1$1'))+'"'}) -join ' '
    $helper=Start-Process -FilePath $pwsh.Source -ArgumentList $argumentText -WindowStyle Hidden -PassThru -RedirectStandardOutput $stdout -RedirectStandardError $stderr
    $launch=$null;$deadline=[DateTime]::UtcNow.AddSeconds(25)
    try {
        while ([DateTime]::UtcNow -lt $deadline) {
            if (Test-Path -LiteralPath $stdout) {
                $raw=Get-Content -LiteralPath $stdout -Encoding UTF8 -ErrorAction SilentlyContinue
                $line=$raw | Where-Object {$_ -match '^\{.*"launchReceipt"'} | Select-Object -Last 1
                if ($line) {$launch=$line | ConvertFrom-Json;break}
            }
            if ($helper.HasExited) {break}
            Start-Sleep -Milliseconds 100
        }
    } finally {$helper.Dispose()}
    if (!$launch) {throw ('未收到验收启动收据；原数据保留。诊断：'+$stderr)}
    if (!$launch -or $launch.sha256 -ne $receipt.sha256) {throw '启动收据校验失败；原数据保留。'}
    if ($remember -and !(Test-Path -LiteralPath $statePath)) {
        New-Item -ItemType Directory -Path $stateDir -Force | Out-Null
        $data=@{identifier=$receipt.identifier;root=$launch.root} | ConvertTo-Json -Compress
        $stream=[IO.File]::Open($statePath,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None)
        try {$bytes=[Text.Encoding]::UTF8.GetBytes($data);$stream.Write($bytes,0,$bytes.Length)} finally {$stream.Dispose()}
    }
    if ($PassThru) {$launch | ConvertTo-Json -Compress}
} catch {Write-Host ('南枫 AI 对齐验收版启动失败：'+$_.Exception.Message) -ForegroundColor Red;exit 1}
