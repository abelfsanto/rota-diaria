# Recriar o APK em Linux x86-64

Requer um JDK 17+ com compilador (validação feita com OpenJDK 21), Bash, Python 3, curl, unzip e sha256sum. Segue os termos do Android SDK. Não são necessários Gradle, uma conta Google ou serviços pagos.

1. Na raiz do projeto: `bash scripts/setup-sdk-linux.sh "$HOME/rota-sdk"` para instalar a plataforma Android 35 r2 e Build Tools 35.0.0, provenientes do servidor oficial da Google, numa pasta nova. Podes usar um SDK existente com estas versões.
2. `ANDROID_SDK_ROOT="$HOME/rota-sdk" bash scripts/build-apk.sh` gera `build/Rota-Diaria.apk`, alinha, assina e verifica o ficheiro. A compilação não usa a rede.
3. Executa `bash scripts/test.sh` para repetir as verificações de armazenamento, GPS e exportação.

O script cria uma identidade de assinatura privada na primeira compilação e reutiliza-a. Por omissão, a pasta é `~/.local/state/rota-diaria/private-signing` (ou a pasta definida por `XDG_STATE_HOME`); podes indicar outra com `ROTA_SIGN_DIR`. Protege essa pasta e guarda uma cópia segura. Não a publiques no repositório, em anexos ou na Play Store.

A chave do APK entregue **não está no ZIP**. Uma compilação tua com outra chave não atualiza a instalação deste APK por cima; desinstalar remove os dados da aplicação. Para atualizar sem reinstalar, é preciso usar a mesma identidade de assinatura e uma versão compatível. Uma compilação repetida com a mesma chave e ferramentas foi comparada byte a byte; uma nova chave altera o hash final.
