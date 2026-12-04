# Validação da v0.9.11

Data: 25/11/2026.

- `node --check` nos dois scripts da extensão SAPO: aprovado.
- `node --test tests/sapo-bridge.test.cjs`: 8 testes aprovados.
- `gradle :app:testDebugUnitTest`: 8 testes aprovados, zero falhas/erros.
- `gradle :app:assembleDebug`: compilação e criação de APK concluídas.
- `gradle :app:compileReleaseKotlin`: compilação Kotlin release concluída.
- Compilação final conjunta: BUILD SUCCESSFUL.
- Wrapper Gradle 8.10.2 gerado e incluído.
- Identificador e versão verificados no APK debug: pt.caixa6, 0.9.11, código 22.
- Configuração OAuth, manifesto, MainActivity, contas, GmailActivity e Worker
  comparados byte a byte com o ZIP original: preservados.
- Configuração da assinatura release preservada, usando os secrets existentes.

Não foi criado um APK release assinado neste ambiente: a chave privada fica no
GitHub, como no processo original. O workflow incluído executa os testes e cria
o APK release assinado no GitHub.

A compilação foi executada com JDK 17, Gradle 8.10.2 e Android SDK 35. O único aviso
Kotlin existente refere as cores das barras do sistema na MainActivity original.

Não foram executados testes de interface num telemóvel físico nem numa sessão
SAPO/Gmail autenticada. Essa verificação cabe aos testes do utilizador solicitados
para esta entrega. Os testes automáticos verificam o diário de notificações e a
integração SAPO com um modelo simulado, incluindo mudança de UID durante movimentos.
