# Download Maven dependencies manually
$baseUrl = "https://repo1.maven.org/maven2"

# Create lib directory
New-Item -ItemType Directory -Force -Path "lib"

# Download MySQL Connector
Write-Host "Downloading MySQL Connector..."
Invoke-WebRequest -Uri "$baseUrl/com/mysql/mysql-connector-j/8.0.33/mysql-connector-j-8.0.33.jar" -OutFile "lib/mysql-connector-j-8.0.33.jar"

# Download OkHttp
Write-Host "Downloading OkHttp..."
Invoke-WebRequest -Uri "$baseUrl/com/squareup/okhttp3/okhttp/4.12.0/okhttp-4.12.0.jar" -OutFile "lib/okhttp-4.12.0.jar"

# Download Okio (required by OkHttp)
Write-Host "Downloading Okio..."
Invoke-WebRequest -Uri "$baseUrl/com/squareup/okio/okio/3.6.0/okio-3.6.0.jar" -OutFile "lib/okio-3.6.0.jar"

# Download Gson
Write-Host "Downloading Gson..."
Invoke-WebRequest -Uri "$baseUrl/com/google/code/gson/gson/2.10.1/gson-2.10.1.jar" -OutFile "lib/gson-2.10.1.jar"

# Download Kotlin stdlib (required by OkHttp)
Write-Host "Downloading Kotlin stdlib..."
Invoke-WebRequest -Uri "$baseUrl/org/jetbrains/kotlin/kotlin-stdlib/1.9.10/kotlin-stdlib-1.9.10.jar" -OutFile "lib/kotlin-stdlib-1.9.10.jar"

# Download JBCrypt
Write-Host "Downloading JBCrypt..."
Invoke-WebRequest -Uri "$baseUrl/org/mindrot/jbcrypt/0.4/jbcrypt-0.4.jar" -OutFile "lib/jbcrypt-0.4.jar"

# Download Okio JVM
Write-Host "Downloading Okio JVM..."
Invoke-WebRequest -Uri "$baseUrl/com/squareup/okio/okio-jvm/3.6.0/okio-jvm-3.6.0.jar" -OutFile "lib/okio-jvm-3.6.0.jar"

Write-Host "All dependencies downloaded successfully!"
