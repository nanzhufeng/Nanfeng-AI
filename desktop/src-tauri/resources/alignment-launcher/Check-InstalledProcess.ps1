param([Parameter(Mandatory=$true)][string]$ExecutablePath)
$ErrorActionPreference='Stop'
# Child-process module isolation; no user/system environment is modified.
$env:PSModulePath=[IO.Path]::Combine($PSHOME,'Modules')
try {
    $target=[IO.Path]::GetFullPath($ExecutablePath)
    if ([IO.Path]::GetFileName($target) -ine 'nanfeng-ai-desktop-spike.exe') {
        throw '安装程序路径无效。'
    }
    $sid=[Security.Principal.WindowsIdentity]::GetCurrent().User.Value
    foreach ($process in @(Get-CimInstance Win32_Process -Filter "Name='nanfeng-ai-desktop-spike.exe'")) {
        if (!$process.ExecutablePath) { throw '无法确认同名进程路径，已停止本次安装。' }
        if ([IO.Path]::GetFullPath([string]$process.ExecutablePath) -ine $target) { continue }
        $owner=Invoke-CimMethod -InputObject $process -MethodName GetOwnerSid
        if ($owner.ReturnValue -ne 0 -or $owner.Sid -ne $sid) {
            throw '无法确认安装目录进程身份，已停止本次安装。'
        }
        Write-Output '此安装目录的南枫 AI 仍在运行，请保存内容并正常关闭后重试；程序和数据均已保留。'
        exit 2
    }
    exit 0
} catch {
    Write-Output ('安装进程检查失败：'+$_.Exception.Message)
    exit 3
}
