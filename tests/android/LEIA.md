# Testes instrumentados para emulador descartável

Estes testes destinam-se apenas a um Android de testes sem dados de utilizador. Não os executes no telemóvel onde guardas as tuas viagens. A aplicação distribuída não contém testes, pontos artificiais ou uma permissão especial de instrumentação.

As pastas flow/ e gps/ contêm APKs de teste em código-fonte. Compilam-se com a mesma chave e SDK usados para compilar a aplicação, definindo APP_SOURCE e OUT_DIR para cada compilação. O teste flow usa os controlos de acessibilidade reais, abre e fecha um turno e uma viagem e visita o histórico e o resumo. O teste gps inicia outra viagem, espera pela notificação do serviço e por dois pontos recebidos pelo fornecedor GPS do emulador. Usa coordenadas fictícias fornecidas separadamente ao emulador, não coordenadas verdadeiras. Não substitui testes de autonomia, bloqueio do ecrã, sinal fraco ou precisão na estrada num aparelho físico. Só o relatório de execução indica o que realmente passou.

Exemplo a partir da raiz das fontes (Linux), num emulador descartável já iniciado:

```bash
export ANDROID_SDK_ROOT="$HOME/rota-sdk"
export ANDROID_SERIAL=emulator-5554
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 || exit 1
bash scripts/build-apk.sh
APP_SOURCE="$PWD/tests/android/flow" OUT_DIR="$PWD/build/test-flow" bash scripts/build-apk.sh
APP_SOURCE="$PWD/tests/android/gps" OUT_DIR="$PWD/build/test-gps" bash scripts/build-apk.sh
adb install -r build/Rota-Diaria.apk
adb install -r build/test-flow/Rota-Diaria.apk
adb install -r build/test-gps/Rota-Diaria.apk
adb shell am instrument -w pt.rotadiaria.synthetic/.Flow
```

Para o teste GPS são necessárias localização precisa e notificações autorizadas conforme a versão do sistema, e fornecedor GPS do emulador ativo. Executa `adb shell am instrument -w pt.rotadiaria.gpssynthetic/pt.rotadiaria.synthetic.GpsFlow`. Quando existir uma notificação do serviço, usa outra consola para executar `adb emu geo fix -70 30.00000 5 8` e, após 5 segundos, `adb emu geo fix -70 30.00055 5 8`. O teste aprova só se o traçado do registo atual tiver pelo menos dois pontos. Procura o valor final `INSTRUMENTATION_CODE: -1` e as verificações individuais, não apenas o estado de saída do comando adb.
