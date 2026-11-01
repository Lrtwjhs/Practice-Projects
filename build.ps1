# Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
<#
.SYNOPSIS
    云霁天气 · 一键打包（无 Gradle 手工链的程序化版本）

.DESCRIPTION
    把原先散落在命令历史里的一串手工操作固定成一条链，并在打包前自动消除版本号漂移。
   版本号只有 apktool.yml 一个来源，其余全部由它派生（都是变量，不是写死的常量）：
      · manifest 的 versionCode / versionName
      · apktool.yml 的 apkFileName          -> 云霁天气_v<ver>.apk
      · 主页落款 activity_main.xml tvVersion -> Version <ver> ©<year> <author>
      · 归档文件名                           -> 云霁天气_v<ver>.apk
   大小写规则：代码侧（versionName / apkFileName / 文件名）后缀小写 <ver>=3.0.6-beta；
              展示层落款首字母大写 = Version 3.0.6 Beta。传参大小写随意，脚本负责归一化。
   链：
     1) 同步上述四处版本号（落款年份默认当前年，作者从现有落款继承，可 -Author 覆盖）
     2) apktool b  ->  资源与 manifest
     3) javac      ->  src 全量编译（--source 8 / UTF-8 / android-34）
     4) d8         ->  classes.dex（不加 --release，与历史手工链产物一致）
     5) 注 dex     ->  ZIP_DEFLATED（用 STORED 会让包体凭空大 57KB）
     6) zipalign   ->  4 字节对齐
     7) apksigner  ->  v2 + v3，并校验证书指纹与已发布包一致（防止换钥匙导致无法覆盖安装）
     8) 产物校验   ->  版本号、对齐、签名、dex 压缩方式逐项核对

.PARAMETER Author
    落款作者。不传则从现有落款「©2026 Lrtwjhs」里继承，首次使用可显式指定。

.PARAMETER Year
    落款年份。不传则取当前年份，跨年后首次打包会自动更新。

.PARAMETER Version
    目标版本名，如 3.0.7-beta。不传则沿用 apktool.yml 现值。大小写随意：代码侧统一小写，落款统一大写。

.PARAMETER Code
    目标 versionCode。不传时：版本名有变化则自动 +1，否则沿用现值。

.PARAMETER Deliver
    归档到 ..\APP测试发布版\云霁天气\（版本名含 alpha/beta/rc）或 ..\APP正式发布版\云霁天气\。
    不带此开关只在本项目 build\ 下出包，不动发布目录。

.PARAMETER SyncOnly
    只同步版本号与落款，不打包。

.PARAMETER Test
    打包前跑 tests\run-tests.ps1（九组逻辑测试 + 布局强转静态校验）。

.PARAMETER SkipCheck
    跳过布局-代码交叉校验（LayoutCastCheck）。不建议：泛型强转编译期不报错，只在真机崩。

.EXAMPLE
    .\build.ps1
    用当前版本本地打包，不归档。

.EXAMPLE
    .\build.ps1 -Version 3.0.7-beta -Deliver
    升版本、自动 +1 versionCode、同步落款、打包并归档到测试发布版。
#>
param(
    [string]$Version = "",
    [int]$Code = 0,
    [switch]$Deliver,
    [switch]$SyncOnly,
    [switch]$Test,
    [switch]$SkipCheck,
    [string]$ToolDir = "",
    [string]$Apktool = "",
    [string]$Keystore = "",
    [string]$KeyAlias = "androiddebugkey",
    [string]$KeyStorePass = "android",
    [string]$Author = "",
    [int]$Year = 0,
    [string]$OutDir = ""
)

$ErrorActionPreference = "Stop"
$Proj = $PSScriptRoot
$Root = Split-Path -Parent $Proj

function Step($msg) { Write-Host "`n== $msg ==" -ForegroundColor Cyan }
function Info($msg) { Write-Host "   $msg" }
function Warn($msg) { Write-Host "   $msg" -ForegroundColor Yellow }
function Fail($msg) { Write-Host "`n[失败] $msg" -ForegroundColor Red; exit 1 }

# 统一调用外部命令：吞掉正常噪声（javac 的「注:」之类），失败时把输出原样打出来
# PS 5.1 在 ErrorActionPreference=Stop 下会把原生程序写 stderr 当成终止错误，必须局部放开
function Try-Native($exe, [string[]]$arguments) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $out = & $exe @arguments 2>&1
        $code = $LASTEXITCODE
    } finally { $ErrorActionPreference = $prev }
    [pscustomobject]@{ Code = $code; Out = $out }
}

function Invoke-Native($exe, [string[]]$arguments, [string]$what, [switch]$ShowOutput) {
    $r = Try-Native $exe $arguments
    if ($r.Code -ne 0) {
        $r.Out | Where-Object { "$_" -match '\S' } | ForEach-Object { Write-Host "      $_" -ForegroundColor DarkGray }
        Fail "$what 失败（exit $($r.Code)）"
    }
    if ($ShowOutput) {
        $r.Out | Where-Object { "$_" -match '\S' } | ForEach-Object { Info "$_" }
    }
    return $r.Out
}

# Windows 的 python 可能是 WindowsApps 空壳（返回 9009），逐个试到真能跑的那个
function Resolve-Python {
    foreach ($cand in @("python", "python3", "py",
                        "$env:USERPROFILE\.workbuddy\binaries\python\versions\3.13.12\python.exe")) {
        $known = (Get-Command $cand -ErrorAction SilentlyContinue) -ne $null
        if (-not $known -and -not (Test-Path $cand)) { continue }
        $r = Try-Native $cand @("--version")
        if ($r.Code -eq 0) { return $cand }
    }
    return $null
}

# ---------------------------------------------------------------- 工具链
if (-not $ToolDir) { $ToolDir = Join-Path $Root "_toolchain" }

$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { "D:\jdk17" }
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "D:\android-sdk" }
$java = Join-Path $jdk "bin\java.exe"
$javac = Join-Path $jdk "bin\javac.exe"
$keytool = Join-Path $jdk "bin\keytool.exe"
foreach ($p in @($java, $javac, $keytool)) {
    if (-not (Test-Path $p)) { Fail "找不到 $p，请确认 JAVA_HOME（当前 $jdk）" }
}
$env:JAVA_HOME = $jdk

$btRoot = Join-Path $sdk "build-tools"
if (-not (Test-Path $btRoot)) { Fail "找不到 $btRoot，请确认 ANDROID_HOME（当前 $sdk）" }
$btDir = Get-ChildItem $btRoot -Directory |
    Sort-Object { try { [version]$_.Name } catch { [version]"0.0.0" } } |
    Select-Object -Last 1
$bt = $btDir.FullName
$androidJar = Join-Path $sdk "platforms\android-34\android.jar"
if (-not (Test-Path $androidJar)) {
    $pf = Get-ChildItem (Join-Path $sdk "platforms") -Directory | Sort-Object Name | Select-Object -Last 1
    $androidJar = Join-Path $pf.FullName "android.jar"
    Warn "android-34 不在，改用 $androidJar"
}

# apktool.jar 与签名证书：优先固定目录，其次系统临时目录（并自动落位过去）
if (-not $Apktool) {
    $cands = @(
        (Join-Path $ToolDir "apktool.jar"),
        (Join-Path $env:TEMP "apktool.jar")
    )
    $Apktool = $cands | Where-Object { Test-Path $_ } | Select-Object -First 1
    if (-not $Apktool) { Fail "找不到 apktool.jar。请放到 $ToolDir\apktool.jar（或传 -Apktool）" }
    if ($Apktool -like "*$env:TEMP*") {
        New-Item -ItemType Directory -Force -Path $ToolDir | Out-Null
        Copy-Item $Apktool (Join-Path $ToolDir "apktool.jar") -Force
        $Apktool = Join-Path $ToolDir "apktool.jar"
        Warn "apktool.jar 原先只在临时目录，已落位到 $Apktool"
    }
}
if (-not (Test-Path $Apktool)) { Fail "找不到 apktool.jar：$Apktool" }

if (-not $Keystore) {
    $cands = @(
        (Join-Path $ToolDir "debug.keystore"),
        (Join-Path $env:TEMP "debug.keystore")
    )
    $Keystore = $cands | Where-Object { Test-Path $_ } | Select-Object -First 1
    if (-not $Keystore) { Fail "找不到签名证书。请放到 $ToolDir\debug.keystore（或传 -Keystore）" }
    if ($Keystore -like "*$env:TEMP*") {
        New-Item -ItemType Directory -Force -Path $ToolDir | Out-Null
        Copy-Item $Keystore (Join-Path $ToolDir "debug.keystore") -Force
        $Keystore = Join-Path $ToolDir "debug.keystore"
        Warn "debug.keystore 原先只在临时目录，已落位到 $Keystore（临时目录被清就再也签不出可覆盖安装的包）"
    }
}

$btNames = @("aapt2.exe", "zipalign.exe", "apksigner.bat", "d8.bat")
foreach ($n in $btNames) {
    if (-not (Test-Path (Join-Path $bt $n))) { Fail "缺少 build-tools 组件：$bt\$n" }
}
$aapt2 = Join-Path $bt "aapt2.exe"
$zipalign = Join-Path $bt "zipalign.exe"
$apksigner = Join-Path $bt "apksigner.bat"
$d8 = Join-Path $bt "d8.bat"

Info "JDK       $jdk"
Info "SDK       $bt"
Info "apktool   $Apktool"
Info "keystore  $Keystore"
$py = Resolve-Python
if (-not $py) { Warn "未找到可用 python（布局静态校验与 dex 注入都要用它）" }
else { Info "python    $py" }

# ---------------------------------------------------------------- 版本同步
Step "同步版本号"
$ymlPath = Join-Path $Proj "apktool.yml"
if (-not (Test-Path $ymlPath)) { Fail "找不到 apktool.yml" }
$yml = [IO.File]::ReadAllText($ymlPath, [Text.Encoding]::UTF8)
$curName = [regex]::Match($yml, '(?m)^\s*versionName:\s*(\S+)').Groups[1].Value
$curCode = [int][regex]::Match($yml, '(?m)^\s*versionCode:\s*(\d+)').Groups[1].Value
if (-not $curName) { Fail "apktool.yml 里读不到 versionName" }

$newName = if ($Version) { $Version } else { $curName }
if ($newName -notmatch '^\d+\.\d+\.\d+(-[A-Za-z0-9.]+)?$') {
    Fail "版本名格式不对：$newName（应形如 3.0.7-beta）"
}
# 规则（2026-10-28 定案）：代码侧后缀一律小写 —— versionName / apkFileName / 文件名都是 3.0.7-beta；
# 展示层再首字母大写（落款写 Version 3.0.7 Beta）。用户传 3.0.7-Beta 或 3.0.7-BETA 都归一到这里。
$newName = $newName.ToLower()
$newCode = if ($Code -gt 0) { $Code }
           elseif ($newName -ne $curName) { $curCode + 1 }
           else { $curCode }

$wantApkName = "云霁天气_v$newName.apk"
$curApkName = [regex]::Match($yml, '(?m)^\s*apkFileName:\s*(\S+)').Groups[1].Value
$ymlChanged = $false

# -ne 对字符串不区分大小写，这里必须用 -cne，否则「3.0.6-Beta -> 3.0.6-beta」这种纯大小写修正会被当成没变
$nameChanged = $newName -cne $curName
$codeChanged = $newCode -ne $curCode

if ($nameChanged -or $codeChanged) {
    $yml = [regex]::Replace($yml, '(?m)^(\s*versionCode:\s*)\d+', ('${1}' + $newCode))
    $yml = [regex]::Replace($yml, '(?m)^(\s*versionName:\s*)\S+', ('${1}' + $newName))
    $ymlChanged = $true
    Info "apktool.yml : $curName ($curCode) -> $newName ($newCode)"
} else {
    Info "apktool.yml : $newName ($newCode) 未变"
}

# apkFileName 里也藏着版本号（第三处），历史上停在 3.0.5-beta，一并同步
if ($curApkName -cne $wantApkName) {
    $yml = [regex]::Replace($yml, '(?m)^(\s*apkFileName:\s*)\S+', ('${1}' + $wantApkName))
    $ymlChanged = $true
    Info "apkFileName : $curApkName -> $wantApkName"
}

if ($ymlChanged) {
    [IO.File]::WriteAllText($ymlPath, $yml, (New-Object Text.UTF8Encoding($false)))
}

# 落款：activity_main.xml 的 tvVersion 文案，格式 "Version 3.0.6 Beta ©2026 Lrtwjhs"
$layoutPath = Join-Path $Proj "res\layout\activity_main.xml"
$layout = [IO.File]::ReadAllText($layoutPath, [Text.Encoding]::UTF8)
$m = [regex]::Match($layout, 'android:id="@id/tvVersion"[^>]*?android:text="([^"]*)"')
if (-not $m.Success) { Fail "activity_main.xml 里找不到 tvVersion 落款（打包链依赖它做版本展示）" }
$oldText = $m.Groups[1].Value
# 展示层：3.0.6-beta -> "3.0.6 Beta"，Beta 首字母大写（代码侧小写，两处规则不同，别混用）
$verText = $newName -replace '-', ' '
$verText = $verText -replace '\bbeta\b', 'Beta'
$verText = $verText -replace '\balpha\b', 'Alpha'
$verText = $verText -replace '\brc\b', 'RC'
# 落款是三个变量拼出来的：版本（apktool.yml）、年份（默认当前年）、作者（从现有落款继承，可用 -Author 覆盖）。
# 之前把「Version 3.0.6 Beta ©2026 Lrtwjhs」当常量整串写死，跨年或换作者就得手工改。
$yearNow = if ($Year -gt 0) { $Year } else { (Get-Date).Year }
$authorName = $Author
if (-not $authorName -and $oldText -match '©\s*\d{4}\s*(.+?)\s*$') { $authorName = $Matches[1] }
$newText = "Version $verText ©$yearNow"
if ($authorName) { $newText = "$newText $authorName" }
if ($newText -cne $oldText) {
    $layout = $layout.Replace('android:text="' + $oldText + '"', 'android:text="' + $newText + '"')
    [IO.File]::WriteAllText($layoutPath, $layout, (New-Object Text.UTF8Encoding($false)))
    Info "界面落款   : $oldText -> $newText"
} else {
    Info "界面落款   : $newText 未变"
}

# 同步后自检，防止替换没落盘或写了别处
$chk = [IO.File]::ReadAllText($layoutPath, [Text.Encoding]::UTF8)
$chkText = [regex]::Match($chk, 'android:id="@id/tvVersion"[^>]*?android:text="([^"]*)"').Groups[1].Value
if ($chkText -cne $newText) { Fail "落款同步自检失败：期望「$newText」，实际「$chkText」" }

if ($SyncOnly) {
    Write-Host "`n仅同步模式，未打包。" -ForegroundColor Green
    exit 0
}

# ---------------------------------------------------------------- 静态校验
if (-not $SkipCheck) {
    Step "布局-代码交叉校验"
    if (-not $py) {
        Warn "本机无可用 python，跳过（风险：泛型强转类错误只能靠真机炸出来）"
    } else {
        $r = Try-Native $py @((Join-Path $Proj "tests\LayoutCastCheck.py"))
        if ($r.Code -ne 0) {
            $r.Out | ForEach-Object { Write-Host "      $_" }
            Fail "布局与代码强转不一致，已阻止打包"
        }
        $out = $r.Out
        ($out | Where-Object { $_ -match "解析到布局|检查强转点" }) | ForEach-Object { Info $_ }
        Info "PASS"
    }
}

if ($Test) {
    Step "逻辑测试（九组）"
    $r = Try-Native "powershell" @("-ExecutionPolicy", "Bypass", "-File", (Join-Path $Proj "tests\run-tests.ps1"))
    if ($r.Code -ne 0) {
        $r.Out | Where-Object { "$_" -match '\S' } | ForEach-Object { Write-Host "      $_" -ForegroundColor DarkGray }
        Fail "逻辑测试未全绿，已阻止打包"
    }
    Info "九组全绿"
}

# ---------------------------------------------------------------- 编译
Step "编译（javac）"
$bClasses = Join-Path $Proj "build\classes"
$bDex = Join-Path $Proj "build\dex"
Remove-Item -Recurse -Force $bClasses, $bDex -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $bClasses, $bDex | Out-Null
# apktool 的中间目录固定是 build\apk，清掉保证资源全量重编
Remove-Item -Recurse -Force (Join-Path $Proj "build\apk") -ErrorAction SilentlyContinue

$srcFiles = Get-ChildItem (Join-Path $Proj "src") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$jargs = @("-nowarn", "-source", "8", "-target", "8", "-encoding", "UTF-8", "-bootclasspath", $androidJar, "-d", $bClasses) + $srcFiles
$rj = Try-Native $javac $jargs
if ($rj.Code -ne 0) {
    Warn "bootclasspath 方式失败，回退 classpath 再试一次"
    Remove-Item -Recurse -Force $bClasses -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force -Path $bClasses | Out-Null
    $jargs2 = @("-nowarn", "-source", "8", "-target", "8", "-encoding", "UTF-8", "-classpath", $androidJar, "-d", $bClasses) + $srcFiles
    $rj = Try-Native $javac $jargs2
}
if ($rj.Code -ne 0) {
    $rj.Out | Where-Object { "$_" -match '\S' } | ForEach-Object { Write-Host "      $_" -ForegroundColor DarkGray }
    Fail "javac 编译失败"
}
$classCount = (Get-ChildItem $bClasses -Recurse -Filter *.class).Count
Info "编译完成：$classCount 个 class"

# ---------------------------------------------------------------- 资源 + dex
Step "apktool 重建资源"
$baseApk = Join-Path $Proj "build\base.apk"
Remove-Item $baseApk -ErrorAction SilentlyContinue
Invoke-Native $java @("-jar", $Apktool, "b", $Proj, "-o", $baseApk) "apktool b" -ShowOutput | Out-Null
if (-not (Test-Path $baseApk)) { Fail "apktool b 未产出 $baseApk" }
Info ("资源包 {0:N0} 字节" -f (Get-Item $baseApk).Length)

Step "d8 生成 dex"
$argFile = Join-Path $Proj "build\d8-input.txt"
$classList = Get-ChildItem $bClasses -Recurse -Filter *.class | ForEach-Object { $_.FullName }
[IO.File]::WriteAllLines($argFile, $classList, (New-Object Text.UTF8Encoding($false)))
# 与历史手工链一致：不加 --release（该开关会重排去重，dex 与旧包不一致，行为差异无从对照）
Invoke-Native $d8 @("--min-api", "24", "--lib", $androidJar, "--output", $bDex, "@$argFile") "d8" | Out-Null
$dexFile = Join-Path $bDex "classes.dex"
if (-not (Test-Path $dexFile)) { Fail "d8 未产出 classes.dex" }
Info ("classes.dex {0:N0} 字节" -f (Get-Item $dexFile).Length)

Step "注入 dex（必须 DEFLATE）"
# 不能用 .NET ZipArchive 的 Update 模式：它会破坏 apktool 产出的 zip 结构
# （实测 aapt2 直接报 size/crc32 mismatch，AndroidManifest.xml 读不出来）
if (-not $py) { Fail "注入 dex 需要 python，但本机没有可用解释器" }
$pyInject = Join-Path $Proj "build\inject_dex.py"
$injectCode = @'
import os, shutil, sys, zipfile

base, dex, out = sys.argv[1], sys.argv[2], sys.argv[3]
if os.path.exists(out):
    os.remove(out)
shutil.copyfile(base, out)
with zipfile.ZipFile(out, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(dex, 'classes.dex')
with zipfile.ZipFile(out, 'r') as z:
    info = z.getinfo('classes.dex')
    kind = 'DEFLATED' if info.compress_type == zipfile.ZIP_DEFLATED else 'STORED'
    print('%s %d %d' % (kind, info.file_size, info.compress_size))
'@
[IO.File]::WriteAllText($pyInject, $injectCode, (New-Object Text.UTF8Encoding($false)))

$injected = Join-Path $Proj "build\injected.apk"
$r = Try-Native $py @($pyInject, $baseApk, $dexFile, $injected)
$line = ($r.Out | Where-Object { "$_" -match '^(DEFLATED|STORED)\s' } | Select-Object -First 1)
if ($r.Code -ne 0 -or -not $line) {
    $r.Out | Where-Object { "$_" -match '\S' } | ForEach-Object { Write-Host "      $_" -ForegroundColor DarkGray }
    Fail "注入 dex 失败"
}
if ($line -notmatch '^DEFLATED') { Fail "classes.dex 未压缩（stored），注入方式不对：$line" }
$parts = $line -split '\s+'
Info ("注入后 classes.dex 原始 {0:N0} / 压缩 {1:N0} 字节" -f ([int]$parts[1]), ([int]$parts[2]))

# ---------------------------------------------------------------- 对齐 + 签名
Step "zipalign 4 字节对齐"
$aligned = Join-Path $Proj "build\aligned.apk"
Remove-Item $aligned -ErrorAction SilentlyContinue
Invoke-Native $zipalign @("-f", "-p", "4", $injected, $aligned) "zipalign" | Out-Null

Step "apksigner 签名"
$signed = Join-Path $Proj "build\signed.apk"
Remove-Item $signed, "$signed.idsig" -ErrorAction SilentlyContinue
Invoke-Native $apksigner @("sign", "--ks", $Keystore, "--ks-key-alias", $KeyAlias,
    "--ks-pass", "pass:$KeyStorePass", "--key-pass", "pass:$KeyStorePass",
    "--out", $signed, $aligned) "apksigner 签名" | Out-Null
if (-not (Test-Path $signed)) { Fail "apksigner 未产出签名包" }

# ---------------------------------------------------------------- 产物校验
Step "产物校验"

$badging = (Invoke-Native $aapt2 @("dump", "badging", $signed) "aapt2 dump badging") -join "`n"
if ($badging -notmatch "versionCode='(\d+)'\s+versionName='([^']+)'") { Fail "读不出包内版本号" }
$apkCode = [int]$Matches[1]
$apkName = $Matches[2]
if ($apkCode -ne $newCode -or $apkName -cne $newName) {
    Fail "包内版本与期望不符：包内 $apkName ($apkCode)，期望 $newName ($newCode)"
}
Info "版本      $apkName ($apkCode)"

$verify = (Invoke-Native $apksigner @("verify", "--print-certs", $signed) "apksigner verify") -join "`n"
if ($verify -notmatch "SHA-256 digest:\s*([0-9a-fA-F]+)") { Fail "签名校验未通过：`n$verify" }
$apkFp = $Matches[1].ToLower()
Info "签名指纹  $apkFp"

# 与 keystore 自身指纹比对，确认用的是这把钥匙
$kt = (Invoke-Native $keytool @("-list", "-keystore", $Keystore, "-storepass", $KeyStorePass) "keytool 读取证书") -join "`n"
if ($kt -match "SHA-256:\s*([0-9A-Fa-f:]+)") {
    $ksFp = ($Matches[1] -replace ':', '').ToLower()
    if ($ksFp -ne $apkFp) { Fail "签名指纹与 keystore 不符：包 $apkFp / keystore $ksFp" }
    Info "与 keystore 一致"
}

# 与已发布包的指纹比对：换了证书就无法覆盖安装，必须在出包前拦住
$relName = if ($newName -match '(?i)(alpha|beta|rc)') { "APP测试发布版" } else { "APP正式发布版" }
$realRelDir = Join-Path $Root (Join-Path $relName "云霁天气")
$destDir = if ($OutDir) { $OutDir } else { $realRelDir }
$lastApk = $null
if (Test-Path $realRelDir) {
    $lastApk = Get-ChildItem $realRelDir -Filter *.apk | Sort-Object LastWriteTime | Select-Object -Last 1
}
if ($lastApk) {
    $lastFp = ((Invoke-Native $apksigner @("verify", "--print-certs", $lastApk.FullName) "apksigner verify(已发布包)") -join "`n")
    if ($lastFp -match "SHA-256 digest:\s*([0-9a-fA-F]+)") {
        if ($Matches[1].ToLower() -ne $apkFp) {
            Fail "本次证书与已发布包（$($lastApk.Name)）不一致，装上会无法覆盖，已阻止出包"
        }
        Info "与已发布包 $($lastApk.Name) 证书一致"
    }
}

Invoke-Native $zipalign @("-c", "-p", "4", $signed) "zipalign 校验" | Out-Null
Info "对齐      PASS"

# ---------------------------------------------------------------- 归档
$size = (Get-Item $signed).Length
$md5 = (Get-FileHash $signed -Algorithm MD5).Hash.ToLower()
Write-Host ""
Info ("产物      {0:N0} 字节  md5 {1}" -f $size, $md5)

if ($Deliver) {
    Step "归档到发布目录"
    New-Item -ItemType Directory -Force -Path $destDir | Out-Null
    $dest = Join-Path $destDir ("云霁天气_v" + $newName + ".apk")
    Copy-Item $signed $dest -Force
    if (Test-Path "$signed.idsig") { Copy-Item "$signed.idsig" "$dest.idsig" -Force }
    Info $dest
    Info ("{0:N0} 字节" -f (Get-Item $dest).Length)
} else {
    Write-Host ""
    Warn "未归档（未传 -Deliver）。本地包在 build\signed.apk"
    Info "若归档，将落到 $destDir\云霁天气_v$newName.apk"
}

Write-Host "`n完成：$newName ($newCode)" -ForegroundColor Green
