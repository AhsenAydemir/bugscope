// =====================================================================
// BugScope CI/CD Pipeline (Jenkins, Windows)
//
// Akis: Checkout -> Unit Test -> Integration Test -> E2E Test
//       -> AI Agent Test -> Deploy
// Bir asama basarisiz olursa sonraki asamalar CALISMAZ, pipeline durur.
//
// Jenkins'te bir kez yapilacak ayarlar:
//   1) Manage Jenkins > Tools > JDK installations:
//        Name: jdk21   JAVA_HOME: C:\Program Files\Java\jdk-21
//   2) Manage Jenkins > Credentials > (global) > Add Credentials:
//        Kind: Secret text   ID: bugscope-db-password
//        Secret: PostgreSQL sifresi
// =====================================================================

pipeline {
    // Pipeline Jenkins'in kurulu oldugu bilgisayarda (Windows) calisir
    agent any

    // Projeyi Java 21 ile derle (bilgisayarda Java 25 de var, karismasin)
    tools {
        jdk 'jdk21'
    }

    // Poll SCM: Jenkins 2 dakikada bir GitHub'a bakar,
    // yeni commit varsa pipeline'i kendisi baslatir
    triggers {
        pollSCM('H/2 * * * *')
    }

    options {
        // Kodu kendi "Checkout" asamamizda cekecegiz
        skipDefaultCheckout(true)
        // Takilip kalan bir build sonsuza kadar beklemesin
        timeout(time: 30, unit: 'MINUTES')
    }

    environment {
        DEPLOY_PORT = '8082'
        DEPLOY_DIR  = 'C:\\bugscope-deploy'
    }

    stages {

        // 1) CODE COMMIT: GitHub'daki son kodu Jenkins'in calisma klasorune ceker
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        // 2) UNIT TEST: JUnit + Mockito testleri (*Test siniflari, surefire)
        stage('Unit Test') {
            steps {
                bat 'mvnw.cmd -B clean test'
            }
            post {
                // Test gecse de kalsa da sonuc raporunu Jenkins'e yukle
                always {
                    junit testResults: 'target/surefire-reports/TEST-*.xml', allowEmptyResults: true
                }
            }
        }

        // 3) INTEGRATION TEST: MockMvc + H2 veritabani (*IT siniflari, failsafe)
        //    Kod bir onceki asamada derlendi, burada sadece *IT testleri kosar.
        stage('Integration Test') {
            steps {
                bat 'mvnw.cmd -B failsafe:integration-test failsafe:verify'
            }
            post {
                always {
                    junit testResults: 'target/failsafe-reports/TEST-*IT.xml', allowEmptyResults: true
                }
            }
        }

        // 4) E2E TEST: Selenium ile headless Chrome'da kullanici senaryolari
        //    (*E2E siniflari, "e2e" Maven profili)
        stage('E2E Test') {
            steps {
                bat 'mvnw.cmd -B verify -Pe2e'
            }
            post {
                always {
                    junit testResults: 'target/failsafe-reports/TEST-*E2E.xml', allowEmptyResults: true
                }
            }
        }

        // 5) AI AGENT TEST: LLM tabanli ajan burada calisacak.
        //    Ajan henuz yazilmadi; yazilinca bu asamanin icine eklenecek.
        stage('AI Agent Test') {
            steps {
                echo 'AI Agent asamasi: ajan henuz eklenmedi, bu asama simdilik atlaniyor.'
            }
        }

        // 6) DEPLOY: jar'i uret, prod profiliyle (PostgreSQL) 8082 portunda calistir,
        //    sonra uygulamanin gercekten acildigini kontrol et (health check)
        stage('Deploy') {
            options {
                // Deploy 5 dakikada bitmezse takilmis say ve durdur
                timeout(time: 5, unit: 'MINUTES')
            }
            steps {
                // Calistirilabilir jar dosyasini uret (testler zaten gecti, tekrar kosma)
                bat 'mvnw.cmd -B package -DskipTests'

                // Veritabani sifresi Jenkins Credentials'tan gelir, dosyaya yazilmaz
                withCredentials([string(credentialsId: 'bugscope-db-password', variable: 'DB_PASSWORD')]) {
                    // JENKINS_NODE_COOKIE: build bitince Jenkins uygulamayi kapatmasin
                    withEnv(['JENKINS_NODE_COOKIE=dontKillMe']) {
                        powershell '''
                            $ErrorActionPreference = 'Stop'

                            # Eski surum calisiyorsa durdur (8082 portunu dinleyen surec)
                            $old = Get-NetTCPConnection -LocalPort $env:DEPLOY_PORT -State Listen -ErrorAction SilentlyContinue
                            foreach ($c in $old) {
                                Write-Host "Eski uygulama durduruluyor (PID $($c.OwningProcess))"
                                Stop-Process -Id $c.OwningProcess -Force
                            }
                            Start-Sleep -Seconds 3

                            # Jar'i deploy klasorune kopyala
                            New-Item -ItemType Directory -Force -Path $env:DEPLOY_DIR | Out-Null
                            Copy-Item -Force 'target\\bugscope-0.0.1-SNAPSHOT.jar' "$env:DEPLOY_DIR\\bugscope.jar"

                            # Uygulamayi arka planda baslat.
                            # Loglari cmd.exe'nin ">" yonlendirmesiyle yaziyoruz. Start-Process'in
                            # -RedirectStandardOutput secenegini KULLANMIYORUZ: o secenek Jenkins'in
                            # cikti baglantisini java surecine devrettigi icin bu adim hic bitmiyordu.
                            $java = "$env:JAVA_HOME\\bin\\java.exe"
                            $cmdLine = "/c `"`"$java`" -jar bugscope.jar --spring.profiles.active=prod --server.port=$env:DEPLOY_PORT > app.log 2> app-error.log`""
                            Start-Process -FilePath 'cmd.exe' -ArgumentList $cmdLine -WorkingDirectory $env:DEPLOY_DIR -WindowStyle Hidden
                            Write-Host "Uygulama baslatildi: http://localhost:$env:DEPLOY_PORT"
                        '''
                    }
                }

                // Health check: giris sayfasi 90 saniye icinde 200 donmeli
                powershell '''
                    $url = "http://localhost:$env:DEPLOY_PORT/login"
                    for ($i = 1; $i -le 30; $i++) {
                        try {
                            $r = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 5
                            if ($r.StatusCode -eq 200) {
                                Write-Host "Health check BASARILI: $url -> 200"
                                exit 0
                            }
                        } catch {
                            Write-Host "Deneme $i/30: uygulama henuz hazir degil..."
                        }
                        Start-Sleep -Seconds 3
                    }
                    Write-Host "Health check BASARISIZ. Log: $env:DEPLOY_DIR\\app-error.log"
                    exit 1
                '''
            }
        }
    }

    post {
        success {
            echo 'Pipeline BASARILI: tum testler gecti, uygulama http://localhost:8082 adresinde calisiyor.'
        }
        failure {
            echo 'Pipeline BASARISIZ: hangi asamanin kirmizi oldugunu ve Test Result raporunu kontrol et.'
        }
    }
}
