<div align="center">
  <img src="docs/banner.svg" alt="Rota Diária — Cada quilómetro conta" width="100%">
  <br>
  <strong>Diário de condução offline para Android</strong>
  <br><br>
  <img src="https://img.shields.io/badge/Android-8%2B-3DDC84?logo=android&logoColor=white" alt="Android 8+">
  <img src="https://img.shields.io/badge/Java-native-E76F51?logo=openjdk&logoColor=white" alt="Java nativo">
  <img src="https://img.shields.io/badge/SQLite-local-168AAD?logo=sqlite&logoColor=white" alt="SQLite local">
  <img src="https://img.shields.io/badge/Internet-sem%20permiss%C3%A3o-047857" alt="Sem permissão Internet">
  <img src="https://img.shields.io/badge/Vers%C3%A3o-1.0.0-233554" alt="Versão 1.0.0">
  <img src="https://img.shields.io/badge/License-MIT-66E3B0" alt="MIT">
</div>

## O que é?

**Rota Diária** é uma aplicação Android nativa para registar turnos de condução, receitas, custos, quilómetros e percursos. Foi pensada para quem quer compreender a rentabilidade de cada dia sem entregar os seus dados a um servidor.

Funciona offline, sem conta, publicidade, bibliotecas externas de runtime ou integração com plataformas de transporte.

| 🚗 Agora | 📒 Histórico | 📈 Resumo |
| --- | --- | --- |
| Inicia o turno e a viagem, regista GPS opcional e distingue km com passageiro e vazios. | Edita viagens, consulta o traçado e exporta CSV ou GPX. | Compara receitas, custos, saldo, quilómetros e tempo por período. |

## Destaques técnicos

- **Código Java nativo** e interface Android; mínimo API 26, compilação e alvo API 35.
- **Persistência SQLite** com chaves, restrições e triggers que protegem os intervalos e registos ativos.
- **GPS opcional**, ativado apenas durante uma viagem por ação explícita, através de serviço em primeiro plano.
- **Filtro de localização** para rejeitar leituras imprecisas, deslocações impossíveis e saltos por perda de sinal.
- **Exportação CSV/GPX** por ação do utilizador, com dados locais. O traçado não necessita de mapa online.
- **Sem permissão de Internet.** Não existe servidor, conta ou transmissão automática de localização.

## Arquitetura

```mermaid
flowchart LR
    UI[MainActivity] --> Store[(DriveStore · SQLite)]
    UI --> Service[TrackingService]
    Service --> GPS[GpsFilter]
    GPS --> Store
    Store --> Export[TripExport]
    Export --> Files[CSV / GPX]
```

| Componente | Responsabilidade |
|---|---|
| `MainActivity.java` | Ecrãs, controlos, registo e resumo |
| `DriveStore.java` | Esquema SQLite e transações |
| `TrackingService.java` | Ciclo de vida e notificações do GPS |
| `GpsFilter.java` | Validação de pontos e cálculo de distância |
| `TripExport.java` | Serialização CSV e GPX |

## Compilar

Em Linux x86-64, com JDK 17+, Python 3 e Bash. Consulta [o guia completo](scripts/COMPILAR.md) e os termos do Android SDK antes de instalar ferramentas.

```bash
bash scripts/setup-sdk-linux.sh "$HOME/rota-sdk"
ANDROID_SDK_ROOT="$HOME/rota-sdk" bash scripts/build-apk.sh
```

O APK fica em `build/Rota-Diaria.apk`. O script gere uma chave local privada, que nunca deve ser publicada. Uma nova chave não atualiza uma instalação assinada com outra identidade. Exporta os registos antes de desinstalar a app.

## Testar

```bash
bash scripts/test.sh
```

| Área | Verificações host reexecutadas |
| --- | ---: |
| SQLite (esquema real) | 9 |
| Filtro GPS (JVM) | 16 |
| Exportação CSV/GPX (JVM) | 33 |
| **Total** | **58** |

Todos os testes utilizam dados de exemplo, não viagens pessoais. A publicação foi preparada com uma nova execução dos testes host. O APK original de dezembro de 2026 abriu num emulador Android 8; o teste de GPS e autonomia num dispositivo físico ainda está pendente. Consulta [validação e limitações](docs/VALIDACAO.md).

## Privacidade e utilização responsável

A aplicação só regista localização quando é ativada numa viagem. Os dados ficam no dispositivo, numa base local, e as exportações contêm informação em claro. O utilizador decide o que partilhar. Utiliza os controlos apenas com o veículo parado. Mais em [PRIVACIDADE.md](docs/PRIVACIDADE.md).

## Estrutura

```text
app/      AndroidManifest, Java, recursos XML
scripts/  compilação, SDK e testes host
tests/    SQLite, GPS, exportação e instrumentação
docs/     arquitetura, validação, privacidade e utilização
```

## Contribuir

Consulta [CONTRIBUTING.md](CONTRIBUTING.md). O código original está sob a [licença MIT](LICENSE). O Android SDK é obtido separadamente, segundo os respetivos termos.

## English summary

An offline, native Android driving diary with local SQLite persistence, optional GPS track recording, CSV/GPX export and trip profitability summaries. No Internet permission, accounts or remote backend.

---

Projeto independente, em português de Portugal. Não é afiliado à Uber, Bolt ou inDrive, nem um serviço de transporte ou navegação.
