# Maven Central Portal 发布脚本（默认干跑，不自动上传）
#
# 用法（PowerShell，在 gyps-release-wt 根目录执行）：
#   1) 仅打包 + 校验（默认）：
#        .\scripts\publish-central-bundle.ps1
#   2) 打包后上传（必须显式加 -Upload，且凭据来自环境变量）：
#        $env:CENTRAL_PORTAL_USERNAME="..." ; $env:CENTRAL_PORTAL_PASSWORD="..."
#        .\scripts\publish-central-bundle.ps1 -Upload
#
# 凭据来源（按优先级）：
#   - 环境变量 CENTRAL_PORTAL_USERNAME / CENTRAL_PORTAL_PASSWORD
#   - ~/.gradle/gradle.properties 里的同名属性
# 严禁把任何凭据写进仓库文件。

param(
    [switch]$Upload,
    [string]$Version = "",
    [string]$BundlePath = ""
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot

if (-not $Version) {
    $propsLine = Select-String -Path "gradle.properties" -Pattern '^VERSION_NAME=' | Select-Object -First 1
    if (-not $propsLine) { throw "gradle.properties 里找不到 VERSION_NAME" }
    $Version = ($propsLine.Line -split '=', 2)[1].Trim()
}

$bundleDir = Join-Path $repoRoot "build/central-bundles"
$bundle = if ($BundlePath) { $BundlePath } else { Join-Path $bundleDir "central-bundle-$Version.zip" }

Write-Host "==> 版本: $Version"

# 1) 先产出 staging 产物（不签名也要有 aar/jar/pom/module；签名需自行配置 signing.gnupg.keyName）
Write-Host "==> 生成 staging 产物（:swallow + :foundation-bom + :foundation-contracts + :foundation-legacy-compat）"
& .\gradlew.bat :swallow:publishAllPublicationsToLocalStagingRepository :foundation-bom:publishAllPublicationsToLocalStagingRepository :foundation-contracts:publishAllPublicationsToLocalStagingRepository :foundation-legacy-compat:publishAllPublicationsToLocalStagingRepository --console=plain
if ($LASTEXITCODE -ne 0) { throw "staging 发布失败，退出码 $LASTEXITCODE" }

# 2) 打包 bundle
Write-Host "==> 打包 Central bundle"
& .\gradlew.bat packageCentralBundle --console=plain
if ($LASTEXITCODE -ne 0) { throw "packageCentralBundle 失败，退出码 $LASTEXITCODE" }
if (-not (Test-Path $bundle)) { throw "未找到 bundle: $bundle" }

$size = (Get-Item $bundle).Length
Write-Host "==> bundle: $bundle ($size bytes)"

# 3) 结构校验：必须有 .pom，签名开启时必须成对出现 .asc
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead($bundle)
try {
    $names = $zip.Entries | ForEach-Object { $_.FullName }
    $poms = $names | Where-Object { $_ -like "*.pom" }
    $jars = $names | Where-Object { $_ -like "*.jar" -and $_ -notlike "*-sources.jar" -and $_ -notlike "*-javadoc.jar" }
    $aars = $names | Where-Object { $_ -like "*.aar" }
    $ascs = $names | Where-Object { $_ -like "*.asc" }
    $sources = $names | Where-Object { $_ -like "*-sources.jar" }
    $javadocs = $names | Where-Object { $_ -like "*-javadoc.jar" }
    Write-Host (("     pom={0} jar={1} aar={2} sources={3} javadoc={4} asc={5}" -f $poms.Count, $jars.Count, $aars.Count, $sources.Count, $javadocs.Count, $ascs.Count))
    if ($poms.Count -lt 4) { throw "bundle 至少应含 dream-whale / foundation-bom / foundation-contracts / foundation-legacy-compat 四个 pom" }
    if ($jars.Count -lt 1) { throw "缺少 foundation-contracts 的 jar" }
    if ($aars.Count -lt 2) { throw "缺少 dream-whale 或 foundation-legacy-compat 的 aar" }
    if ($sources.Count -lt 3) { throw "缺少 -sources.jar（Central 必需，dream-whale / foundation-contracts / foundation-legacy-compat 各一）" }
    if ($javadocs.Count -lt 3) { throw "缺少 -javadoc.jar（Central 必需，dream-whale / foundation-contracts / foundation-legacy-compat 各一）" }
    foreach ($coord in @(
        "io/github/hpuhsp/dream-whale/$Version/dream-whale-$Version",
        "io/github/hpuhsp/foundation-bom/$Version/foundation-bom-$Version",
        "io/github/hpuhsp/foundation-contracts/$Version/foundation-contracts-$Version",
        "io/github/hpuhsp/foundation-legacy-compat/$Version/foundation-legacy-compat-$Version"
    )) {
        if (-not ($names -contains "$coord.pom")) { throw "bundle 缺少 $coord.pom" }
    }
    foreach ($coord in @(
        "io/github/hpuhsp/dream-whale/$Version/dream-whale-$Version",
        "io/github/hpuhsp/foundation-contracts/$Version/foundation-contracts-$Version",
        "io/github/hpuhsp/foundation-legacy-compat/$Version/foundation-legacy-compat-$Version"
    )) {
        if (-not ($names -contains "$coord-sources.jar")) { throw "bundle 缺少 $coord-sources.jar" }
        if (-not ($names -contains "$coord-javadoc.jar")) { throw "bundle 缺少 $coord-javadoc.jar" }
    }
    if ($ascs.Count -eq 0) {
        Write-Warning "未发现 .asc 签名：本地未配置 signing.gnupg.keyName / signingInMemoryKey，Central 会拒绝该 bundle"
    } else {
        foreach ($n in ($names | Where-Object { -not $_.EndsWith("/") -and $_ -notlike "*.asc" -and $_ -notlike "*.md5" -and $_ -notlike "*.sha1" -and $_ -notlike "maven-metadata*" })) {
            if (-not ($names -contains "$n.asc")) { Write-Warning "缺签名: $n.asc" }
            if (-not ($names -contains "$n.md5")) { Write-Warning "缺校验: $n.md5" }
            if (-not ($names -contains "$n.sha1")) { Write-Warning "缺校验: $n.sha1" }
        }
    }
}
finally { $zip.Dispose() }

# 4) 上传（必须显式 -Upload）
if (-not $Upload) {
    Write-Host "==> 干跑完成：未上传。确认无误后加 -Upload 并配置 CENTRAL_PORTAL_* 凭据再执行。"
    exit 0
}

$user = $env:CENTRAL_PORTAL_USERNAME
$pass = $env:CENTRAL_PORTAL_PASSWORD
if (-not $user -or -not $pass) {
    $gradleProps = Join-Path $HOME ".gradle/gradle.properties"
    if (Test-Path $gradleProps) {
        $u = Select-String -Path $gradleProps -Pattern '^CENTRAL_PORTAL_USERNAME=' | Select-Object -First 1
        $p = Select-String -Path $gradleProps -Pattern '^CENTRAL_PORTAL_PASSWORD=' | Select-Object -First 1
        if (-not $user -and $u) { $user = ($u.Line -split '=', 2)[1].Trim() }
        if (-not $pass -and $p) { $pass = ($p.Line -split '=', 2)[1].Trim() }
    }
}
if (-not $user -or -not $pass) {
    throw "未提供 CENTRAL_PORTAL_USERNAME / CENTRAL_PORTAL_PASSWORD（环境变量或 ~/.gradle/gradle.properties）"
}

$pair = "{0}:{1}" -f $user, $pass
$auth = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($pair))

Write-Host "==> 上传到 Central Portal（publishingType=AUTOMATIC，校验通过后自动发布）"
$url = "https://central.sonatype.com/api/v1/publisher/upload?publishingType=AUTOMATIC&name=io.github.hpuhsp-$Version"
$resp = & curl.exe -sS -f -X POST $url -H "Authorization: Bearer $auth" -F "bundle=@$bundle"
if ($LASTEXITCODE -ne 0) { throw "Central Portal 上传失败，退出码 $LASTEXITCODE" }

Write-Host "==> deploymentId: $resp"
Write-Host "==> 正在查询校验状态..."
for ($i = 0; $i -lt 12; $i++) {
    Start-Sleep -Seconds 5
    $st = Invoke-RestMethod -Method Post -Uri "https://central.sonatype.com/api/v1/publisher/status?id=$resp" -Headers @{ Authorization = "Bearer $auth" }
    Write-Host ("    [{0}] deploymentState={1}" -f ($i + 1), $st.deploymentState)
    if ($st.deploymentState -in @("VALIDATED", "PUBLISHED", "FAILED")) {
        if ($st.deploymentState -eq "FAILED") {
            Write-Host ($st | ConvertTo-Json -Depth 6)
            throw "Central Portal 校验失败"
        }
        break
    }
}
Write-Host "==> 可在 https://central.sonatype.com/publishing/deployments 查看详情"
