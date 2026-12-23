# Validação da Rota Diária 1.0.0

- Java nativo, pacote `pt.rotadiaria.app`, mínimo Android 8 (API 26), compilação/target Android 15 (API 35).
- APK compilado duas vezes, byte a byte igual, alinhado e assinado. Assinaturas Android v2 e v3 verificadas. O manifesto do APK não contém permissão de Internet, não autoriza backup do sistema e não exporta o serviço de localização.
- **9/9 verificações SQLite**: persistência, chaves, proteção de registos ativos, duplicação, intervalos, sobreposição, atualização da distância e recuperação de transações. Host SQLite com esquema real; não é execução em telefone.
- **16/16 verificações JVM** do filtro GPS (precisão, saltos, segmentos, distância e intervalo).
- **33 verificações JVM** do CSV/GPX (critérios de separação, arredondamento, caracteres e texto hostil).
- Os testes usam registos fictícios. Não há ficheiros pessoais, bases de dados reais nem chave privada no pacote.

O GPS usa o serviço em primeiro plano indicado na [documentação Android](https://developer.android.com/develop/background-work/services/fgs/service-types#location). Em Android 13 ou posterior, esta aplicação escolhe só iniciar a gravação se também tiver autorização de [notificações](https://developer.android.com/develop/ui/views/notifications/notification-permission), para poderes pará-la de forma visível. O comportamento do HyperOS com o ecrã desligado, poupança de bateria ou perda real de sinal ainda não está comprovado num dispositivo físico. Faz um teste curto antes de usares nas viagens de trabalho.

Resultados históricos referem-se ao APK original, não a um APK novo deste repositório. As ferramentas de compilação não são necessárias para instalar o APK. Para recompilar a partir do código, consulta `scripts/COMPILAR.md`.

## APK em Android

A versão assinada foi instalada pelo gestor de pacotes e abriu a atividade principal num emulador oficial AOSP Android 8 x86. Esse procedimento usou o mesmo SHA-256 do APK distribuído. Não houve instalação num dispositivo do utilizador. Os testes de localização do mundo real, ecrã desligado e prolongamento da bateria no HyperOS continuam por fazer.

## Verificação desta cópia

Em 23/12/2026, 9 verificações SQLite, 16 casos GPS JVM e 33 asserções CSV/GPX foram reexecutados em ambiente Linux com sucesso. Não foi recompilado nem instalado um APK nesta preparação.
