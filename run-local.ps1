#requires -Version 5.1
$ErrorActionPreference = 'Stop'

class LocalRunException : System.Exception {
    LocalRunException([string]$message) : base($message) {}
}

function Read-DatabaseSettings {
    param([string]$Path)

    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        throw [LocalRunException]::new('프로젝트 루트에 .env가 없습니다. .env.example을 복사하고 DB 설정을 입력하세요.')
    }

    $names = 'JPETSTORE_DB_URL', 'JPETSTORE_DB_USER', 'JPETSTORE_DB_PASSWORD'
    $settings = @{}
    foreach ($line in Get-Content -LiteralPath $Path -Encoding UTF8) {
        if ($line -notmatch '^\s*(JPETSTORE_DB_URL|JPETSTORE_DB_USER|JPETSTORE_DB_PASSWORD|JPETSTORE_AI_BASE_URL|JPETSTORE_AI_CONNECT_TIMEOUT_MS|JPETSTORE_AI_READ_TIMEOUT_MS|JPETSTORE_AI_MAX_RESPONSE_BYTES)\s*=(.*)$') {
            continue
        }

        $name = $Matches[1]
        $raw = $Matches[2].TrimStart()
        if ($raw.StartsWith("'")) {
            if ($raw -notmatch "^'((?:[^'\\]|\\.)*)'\s*(?:#.*)?$") {
                throw [LocalRunException]::new("$name 값의 작은따옴표를 확인하세요.")
            }
            $settings[$name] = $Matches[1] -replace '\\([''\\])', '$1'
        } elseif ($raw.StartsWith('"')) {
            if ($raw -notmatch '^"((?:[^"\\]|\\.)*)"\s*(?:#.*)?$') {
                throw [LocalRunException]::new("$name 값의 큰따옴표를 확인하세요.")
            }
            $settings[$name] = $Matches[1] -replace '\\(["\\])', '$1'
        } else {
            $settings[$name] = ($raw -replace '(^|\s+)#.*$', '').TrimEnd()
        }
    }

    foreach ($name in $names) {
        if ([string]::IsNullOrWhiteSpace($settings[$name])) {
            throw [LocalRunException]::new(".env에 $name 값을 입력하세요.")
        }
    }
    return $settings
}

function Get-DatabaseEndpoint {
    param([string]$JdbcUrl)

    $pattern = '^jdbc:postgresql://(\[[0-9a-fA-F:]+\]|[a-zA-Z0-9][a-zA-Z0-9._-]*)(?::([0-9]{1,5}))?/([^/?#\s]+)(?:\?([^#\s]+))?$'
    if ($JdbcUrl -notmatch $pattern) {
        throw [LocalRunException]::new('DB URL은 jdbc:postgresql://호스트:포트/데이터베이스명 형식의 단일 서버 주소로 입력하세요.')
    }

    $port = if ($Matches[2]) { [int]$Matches[2] } else { 5432 }
    if ($port -lt 1 -or $port -gt 65535) {
        throw [LocalRunException]::new('DB URL의 포트는 1~65535 범위여야 합니다.')
    }
    return @{
        HostName = $Matches[1].Trim('[', ']')
        Port = $port
        Database = [Uri]::UnescapeDataString($Matches[3])
        Options = $Matches[4]
    }
}

function Assert-DatabaseSchema {
    param([hashtable]$Endpoint, [hashtable]$Settings)

    $tcp = [Net.Sockets.TcpClient]::new()
    try {
        $connection = $tcp.ConnectAsync($Endpoint.HostName, $Endpoint.Port)
        if (-not $connection.Wait(5000) -or -not $tcp.Connected) {
            throw [LocalRunException]::new('TCP connection unavailable')
        }
    } catch {
        throw [LocalRunException]::new('PostgreSQL에 TCP 연결할 수 없습니다. 서버나 컨테이너가 실행 중인지, .env의 호스트와 포트가 맞는지 확인하세요.')
    } finally {
        $tcp.Dispose()
    }

    $psql = Get-Command psql.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($psql) {
        $psqlPath = $psql.Source
    } else {
        $installRoot = Join-Path $env:ProgramFiles 'PostgreSQL'
        $psqlPath = Get-ChildItem -LiteralPath $installRoot -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -match '^\d+$' } |
            Sort-Object { [int]$_.Name } -Descending |
            ForEach-Object { Join-Path $_.FullName 'bin\psql.exe' } |
            Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } |
            Select-Object -First 1
    }

    if (-not $psqlPath) {
        throw [LocalRunException]::new('PostgreSQL 스키마 점검에 psql이 필요합니다. PostgreSQL 클라이언트 도구를 설치하거나 psql.exe를 PATH에 추가하세요.')
    }

    # JDBC-specific options can alter the connection in ways psql cannot reproduce.
    $sslMode = 'prefer'
    if ($Endpoint.Options -match '^sslmode=(disable|allow|prefer|require|verify-ca|verify-full)$') {
        $sslMode = $Matches[1]
    } elseif ($Endpoint.Options) {
        throw [LocalRunException]::new('이 JDBC URL 옵션은 psql 사전 점검에서 지원하지 않습니다. docs/POSTGRESQL_SETUP.md에서 지원 옵션과 수동 점검 절차를 확인하세요.')
    }
    if ($Endpoint.Database -match '[=:/\x00-\x1f]') {
        throw [LocalRunException]::new('이 데이터베이스 이름은 psql 사전 점검에서 지원하지 않습니다. docs/POSTGRESQL_SETUP.md에서 수동 점검 절차를 확인하세요.')
    }

    # Use the login role's search path, as the MyBatis queries use unqualified names.
    $schemaQuery = @'
BEGIN READ ONLY;
SET LOCAL statement_timeout = '5s';
SELECT 'schema-check:' || COALESCE(string_agg(required.name, ',' ORDER BY required.name), '')
FROM (VALUES
    ('account'), ('bannerdata'), ('category'), ('inventory'), ('item'), ('lineitem'),
    ('orders'), ('orderstatus'), ('product'), ('profile'), ('sequence'), ('signon'),
    ('supplier'), ('adopt_care_profile')
) AS required(name)
WHERE NOT EXISTS (
    SELECT 1 FROM pg_catalog.pg_class AS relation
    WHERE relation.oid = pg_catalog.to_regclass(required.name)
      AND relation.relkind IN ('r', 'p')
      AND relation.relpersistence <> 't'
);
ROLLBACK;
'@

    $probeEnvironment = @{
        PGPASSWORD = $Settings['JPETSTORE_DB_PASSWORD']
        PGCONNECT_TIMEOUT = '5'
        PGHOSTADDR = $null
        PGSERVICE = $null
        PGOPTIONS = $null
        PGSSLMODE = $sslMode
    }
    $saved = @{}
    try {
        foreach ($name in $probeEnvironment.Keys) {
            $saved[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
            [Environment]::SetEnvironmentVariable($name, $probeEnvironment[$name], 'Process')
        }
        # Keep diagnostics private because native errors can contain connection information.
        $ErrorActionPreference = 'Continue'
        $PSNativeCommandUseErrorActionPreference = $false
        # 표준 입력으로 SQL을 전달해 마지막 ROLLBACK 앞의 SELECT 결과를 받는다.
        $probeOutput = @($schemaQuery | & $psqlPath -X -w -q -A -t "--host=$($Endpoint.HostName)" "--port=$($Endpoint.Port)" `
            "--dbname=$($Endpoint.Database)" "--username=$($Settings['JPETSTORE_DB_USER'])" `
            -v ON_ERROR_STOP=1 2>&1)
        # libpq reports startup failures as text. Keep unrecognized failures separate from authentication.
        if ($LASTEXITCODE -ne 0) {
            $diagnostic = $probeOutput -join "`n"
            if ($diagnostic -match 'password authentication failed|authentication failed for user|no pg_hba\.conf entry|pg_hba\.conf rejects connection|인증 실패|인증에 실패|pg_hba\.conf.+(항목|거부)') {
                throw [LocalRunException]::new('PostgreSQL 인증 또는 접속 권한 확인에 실패했습니다. .env의 DB 계정·비밀번호와 서버의 접속 허용 규칙을 확인하세요.')
            }
            if ($diagnostic -match 'Connection refused|timeout expired|could not connect to server|server closed the connection unexpectedly') {
                throw [LocalRunException]::new('PostgreSQL 서버에 접속할 수 없습니다. 서버 상태와 .env의 호스트·포트를 확인하세요.')
            }
            throw [LocalRunException]::new('PostgreSQL 연결 또는 스키마 조회를 완료하지 못했습니다. DB 이름, TLS·계정 설정과 서버 로그를 확인하세요.')
        }
    } finally {
        foreach ($name in $saved.Keys) {
            [Environment]::SetEnvironmentVariable($name, $saved[$name], 'Process')
        }
    }
    $schemaResult = @($probeOutput | Where-Object { $_ -is [string] -and $_ -cmatch '^schema-check:[a-z_,]*$' })
    if ($schemaResult.Count -ne 1) {
        throw [LocalRunException]::new('PostgreSQL 스키마 점검 결과를 확인할 수 없습니다. psql 설치 상태를 확인하세요.')
    }

    $missing = $schemaResult[0].Substring('schema-check:'.Length)
    if ($missing -eq '') {
        Write-Host '  PostgreSQL 연결 및 필수 테이블 14개를 확인했습니다.'
        return
    }

    $guidance = if ($missing -eq 'adopt_care_profile') {
        '대상 DB와 검색 경로에서 product가 확인되고 adopt_care_profile이 실제로 없다면 src/main/resources/database/jpetstore-postgresql-adopt-care-profile.sql만 수동 적용하세요.'
    } else {
        '기본 테이블 정의는 src/main/resources/database/jpetstore-postgresql-schema.sql에 있습니다. 새 빈 DB는 가이드의 초기화 순서를 따르세요. 기존 DB는 검색 경로와 권한부터 확인하고, 실제 누락이면 백업 후 DB 담당자가 누락 객체와 의존성을 검토해 승인한 복구 SQL만 적용하세요.'
    }
    if ($missing -ne 'adopt_care_profile' -and ($missing -split ',') -contains 'adopt_care_profile') {
        $guidance += ' 기본 스키마와 카탈로그가 준비된 뒤 src/main/resources/database/jpetstore-postgresql-adopt-care-profile.sql을 적용하세요.'
    }
    $missingTables = ($missing -split ',') -join ', '
    throw [LocalRunException]::new("PostgreSQL 필수 테이블 누락 또는 검색 경로에서 확인 불가 ($missingTables).`n$guidance`n적용 명령과 복구 절차는 docs/POSTGRESQL_SETUP.md를 확인하세요.")
}

function Assert-PortAvailable {
    param([int]$Port)

    $listeners = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
    if (-not ($listeners | Where-Object { $_.Port -eq $Port })) {
        return
    }

    $owners = @()
    if (Get-Command Get-NetTCPConnection -ErrorAction SilentlyContinue) {
        $owners = @(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
            Select-Object -ExpandProperty OwningProcess -Unique)
    }
    if ($owners.Count -eq 0) {
        $listenPattern = '^\s*TCP\s+\S+:{0}\s+\S+:0\s+\S+\s+(\d+)\s*$' -f $Port
        $owners = @(& netstat.exe -ano | ForEach-Object {
            if ($_ -match $listenPattern) {
                [int]$Matches[1]
            }
        } | Sort-Object -Unique)
    }
    if ($owners.Count -eq 0) {
        Write-Host '  포트를 사용하는 프로세스의 PID를 확인할 수 없습니다.'
    }
    foreach ($owner in $owners) {
        $process = Get-Process -Id $owner -ErrorAction SilentlyContinue
        $processName = if ($process) { $process.ProcessName } else { '이름 확인 불가' }
        Write-Host "  PID $owner ($processName)"
    }
    throw [LocalRunException]::new("$Port 포트가 사용 중입니다. 해당 앱을 실행한 콘솔에서 Ctrl+C로 종료하거나 서비스 관리 도구에서 정상 종료한 뒤 다시 실행하세요.")
}

$httpPort = 8080
$projectRoot = $PSScriptRoot
$oldEnvironment = @{}
$locationPushed = $false
$succeeded = $false
try {
    Push-Location -LiteralPath $projectRoot
    $locationPushed = $true

    Write-Host '[1/5] 환경변수 설정 확인'
    $settings = Read-DatabaseSettings -Path (Join-Path $projectRoot '.env')
    $endpoint = Get-DatabaseEndpoint -JdbcUrl $settings['JPETSTORE_DB_URL']
    foreach ($name in $settings.Keys) {
        $oldEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
        [Environment]::SetEnvironmentVariable($name, $settings[$name], 'Process')
    }

    Write-Host '[2/5] PostgreSQL 연결 및 필수 스키마 확인'
    Assert-DatabaseSchema -Endpoint $endpoint -Settings $settings

    Write-Host "[3/5] $httpPort 포트 확인"
    Assert-PortAvailable -Port $httpPort

    $wrapper = Join-Path $projectRoot 'mvnw.cmd'
    if (-not (Test-Path -LiteralPath $wrapper -PathType Leaf)) {
        throw [LocalRunException]::new('프로젝트 루트에 Maven Wrapper(mvnw.cmd)가 없습니다.')
    }
    $PSNativeCommandUseErrorActionPreference = $false
    Write-Host '[4/5] Maven 빌드'
    & $wrapper clean package
    if ($LASTEXITCODE -ne 0) {
        throw [LocalRunException]::new("Maven 빌드 또는 테스트가 실패했습니다(종료 코드 $LASTEXITCODE). 위의 Maven 오류를 확인하세요.")
    }

    Write-Host '[5/5] Tomcat 실행'
    Assert-PortAvailable -Port $httpPort
    Write-Host "  실행 주소 http://localhost:${httpPort}/jpetstore/"
    Write-Host '  시작 로그를 확인한 뒤 접속하세요. 종료하려면 Ctrl+C를 누르세요.'
    & $wrapper cargo:run -P tomcat9
    if ($LASTEXITCODE -ne 0) {
        throw [LocalRunException]::new("Tomcat 실행이 종료 코드 $LASTEXITCODE 로 끝났습니다. 위의 Cargo 오류를 확인하세요.")
    }
    $succeeded = $true
} catch {
    # Unexpected exceptions can include arbitrary file or connection details.
    $message = if ($_.Exception -is [LocalRunException]) {
        $_.Exception.Message
    } else {
        '실행 중 오류가 발생했습니다. 마지막 단계의 파일 접근 권한, 필수 도구 설치 상태 및 실행 로그를 확인하세요.'
    }
    [Console]::Error.WriteLine("오류: $message")
} finally {
    foreach ($name in $oldEnvironment.Keys) {
        [Environment]::SetEnvironmentVariable($name, $oldEnvironment[$name], 'Process')
    }
    if ($locationPushed) {
        Pop-Location
    }
}
if (-not $succeeded) {
    exit 1
}
