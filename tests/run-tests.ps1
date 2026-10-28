# 云霁天气逻辑测试一键执行
# 用法：在 PowerShell 里 .\tests\run-tests.ps1
# 说明：这些测试不依赖 Android 运行时，把纯逻辑（指数、城市规则、交互流程）
#       编译成 JVM 程序直接跑；UnitsTest/IndexShiftTest 需要 android.jar 参与编译。

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSCommandPath | Split-Path -Parent
$jdk  = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { "D:\jdk17" }
$sdk  = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "D:\android-sdk" }
$jar  = Join-Path $sdk "platforms\android-34\android.jar"

$javac = Join-Path $jdk "bin\javac.exe"
$java  = Join-Path $jdk "bin\java.exe"
$out   = Join-Path $root "build\test-classes"
$src   = Join-Path $root "build\classes_test"

Write-Host "== 编译产品源码 ==" -ForegroundColor Cyan
Remove-Item -Recurse -Force $src, $out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $src, $out | Out-Null
$srcFiles = Get-ChildItem -Path (Join-Path $root "src") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& $javac -nowarn -source 8 -target 8 -encoding UTF-8 -classpath $jar -d $src $srcFiles
if ($LASTEXITCODE -ne 0) { Write-Host "产品源码编译失败" -ForegroundColor Red; exit 1 }

Write-Host "== 编译测试替身（android / org.json 的最小可用实现） ==" -ForegroundColor Cyan
# android.jar 里的 Color 与 org.json 全是 Stub!，一调用就抛；有了替身，
# Prefs / Models / WeatherApi 这些以前只能在「照抄模型」里间接验证的类才能真跑起来
$shimSrc = Join-Path $root "tests\shim"
if (Test-Path $shimSrc) {
    $shimFiles = Get-ChildItem -Path $shimSrc -Recurse -Filter *.java | ForEach-Object { $_.FullName }
    & $javac -encoding UTF-8 -nowarn -d $out $shimFiles
    if ($LASTEXITCODE -ne 0) { Write-Host "测试替身编译失败" -ForegroundColor Red; exit 1 }
}

Write-Host "== 编译测试 ==" -ForegroundColor Cyan
$testFiles = Get-ChildItem -Path (Join-Path $root "tests") -Filter *.java | ForEach-Object { $_.FullName }
# 替身目录 $out 必须排在 android.jar 之前，否则拿到的是会抛 Stub! 的原版
& $javac -encoding UTF-8 -nowarn -classpath "$out;$src;$jar" -d $out $testFiles
if ($LASTEXITCODE -ne 0) { Write-Host "测试编译失败" -ForegroundColor Red; exit 1 }

Write-Host "== 执行 ==" -ForegroundColor Cyan
$failed = 0
foreach ($t in @("CityDBTest","CityFlowTest","MainActivityFlowTest","CityStateMachineTest","CityRuleTest","DragShiftTest","IndexShiftTest","StressTest","DeepCoverTest","UnitsTest","WindDirTest","UpgradeTest","Unit200Test","Unit300Test","Unit400Test")) {
    $result = & $java -classpath "$out;$src;$jar" $t 2>&1
    $line = ($result | Select-Object -Last 1)
    if ($line -match "PASS") {
        Write-Host ("  {0,-16} {1}" -f $t, $line) -ForegroundColor Green
    } else {
        Write-Host ("  {0,-16} {1}" -f $t, $line) -ForegroundColor Red
        $result | Select-Object -First 6 | ForEach-Object { Write-Host "      $_" }
        $failed++
    }
}

# 100 项单元测试：跑在产品真实实现上（Prefs / Models / WeatherApi / Units / WCode / Lunar / 顶栏配色）
# 判定看「缺陷数」，不看整行是否含 PASS——有缺陷时它一定会红，红即待修清单
Write-Host ("  {0,-16} " -f "Unit100Test") -NoNewline
$u100 = & $java -classpath "$out;$src;$jar" Unit100Test 2>&1
$summary = ($u100 | Where-Object { $_ -match "断言总数" })
$failLine = ($u100 | Where-Object { $_ -match "缺陷清单" })
if ($summary -match "缺陷 0") {
    Write-Host ($summary -replace "^-+ ", "") -ForegroundColor Green
} else {
    Write-Host ($summary -replace "^-+ ", "") -ForegroundColor Red
    $show = $false
    foreach ($l in $u100) {
        if ($l -match "缺陷清单") { $show = $true; continue }
        if ($show -and $l.Trim() -ne "") { Write-Host "      $l" }
    }
    $failed++
}

# 布局-代码交叉校验：这类错误编译期查不出，只在真机运行时崩
# （曾经出过 LinearLayout 被强转成 ScrollView，进城市页必崩）
# Windows 的 python 可能是 WindowsApps 空壳（执行返回 9009），要逐个试到真能跑的那个
Write-Host ("  {0,-16} " -f "LayoutCastCheck") -NoNewline
$pyExe = $null
$prevEap = $ErrorActionPreference
$ErrorActionPreference = "Continue"
foreach ($cand in @("python", "python3", "py",
                    "$env:USERPROFILE\.workbuddy\binaries\python\versions\3.13.12\python.exe")) {
    $known = (Get-Command $cand -ErrorAction SilentlyContinue) -ne $null
    if (-not $known -and -not (Test-Path $cand)) { continue }
    try {
        $probe = & $cand --version 2>&1
        if ($LASTEXITCODE -eq 0 -and $probe) { $pyExe = $cand; break }
    } catch {
        # 空壳或不可执行，继续试下一个
    }
}
$ErrorActionPreference = $prevEap
if (-not $pyExe) {
    Write-Host "SKIP（本机无可用 python）" -ForegroundColor Yellow
} else {
    $layoutCheck = & $pyExe (Join-Path $root "tests\LayoutCastCheck.py") 2>&1
    if ($LASTEXITCODE -eq 0) {
        Write-Host "ALL PASS（强转类型与布局控件类型一致）" -ForegroundColor Green
    } else {
        Write-Host "FAIL" -ForegroundColor Red
        $layoutCheck | ForEach-Object { Write-Host "      $_" }
        $failed++
    }
}

if ($failed -eq 0) { Write-Host "全部通过" -ForegroundColor Green; exit 0 }
Write-Host "$failed 个测试组失败" -ForegroundColor Red
exit 1
