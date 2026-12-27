# Validação da v0.9.16 — 27/12/2026

## Leitor Gmail

- Janela do leitor com margens para barras de estado/navegação, recortes e teclado,
  usando WindowInsetsCompat. Aplicação idempotente: não acumula margens quando
  o Android volta a enviar insets ou quando muda a orientação.
- Voltar e Ações numa barra fixa superior; Responder numa área fixa inferior.
- Botões criados com o contexto/tema da janela e cores explícitas de texto/fundo.
- Cabeçalho e anexos com deslocação própria e altura limitada/adaptável ao espaço.
- Corpo HTML/WebView ou corpo de texto/ScrollView com área de altura delimitada,
  independente dos controlos; leitura, imagens e hiperligações preservadas.
- Responder e Ações fecham o leitor antes de abrir o editor/menu seguinte.
- Limpeza do WebView ao fechar preservada.

## Verificações executadas

- Gradle 8.10.2, JDK 17 e SDK 35: debug e release BUILD SUCCESSFUL.
- 33 testes Kotlin aprovados, zero falhas ou testes ignorados.
- Desses testes, 14 verificam o novo leitor com Robolectric: sete cenários em
  Android 9/API 28 e Android 15/API 35. Incluem margens das barras, assuntos longos,
  rotação, aplicação repetida de margens, texto a 200%, Voltar, Ações e Responder.
- Mantidos/aprovados os 19 testes anteriores: notificações, anexos e sessões SAPO.
- 22 testes JavaScript SAPO aprovados com Node v24.24.0.
- Lint vital da versão release aprovado.
- APK release verificado: pt.caixa6, versão 0.9.16, código de versão 27.
- Assinatura APK verificada com chave local exclusiva de validação. Essa chave
  não é distribuída; a assinatura final mantém os secrets existentes no GitHub.
- Scripts SAPO e manifesto da extensão dentro do APK comparados com o projeto.
- XML e integridade CRC do ZIP verificados.

## Preservação

- Scripts SAPO, Caixa6App, contador v0.9.15, seletor de anexos, PNG do ícone,
  recursos/configuração das contas e workflow comparados com a v0.9.15.
- Código Gmail fora da construção da janela do leitor comparado byte a byte:
  processamento MIME, HTML, imagens CID, anexos, links, envio, etiquetas e ações
  mantidos. Não foram alteradas mensagens, logins nem dados do utilizador.
- Robolectric é uma dependência exclusiva dos testes, não do APK de produção.

## Limites e confirmação no dispositivo

Os testes do leitor executam vistas Android simuladas em JVM. Não foi realizado
um teste físico com a conta Gmail autenticada ou com o email da captura.
Após instalar como atualização, confirmar: abrir email HTML e de texto; usar
Voltar, Ações e Responder; ver anexos; mover mensagem; rodar o telemóvel; aumentar
texto; e verificar se os botões ficam afastados das barras do Android.

## Carregar no GitHub

Extrair o ZIP e carregar as pastas app e tests na raiz do repositório, guardando
um commit novo. A pasta app inclui GmailReaderDialog.kt, os testes do leitor e
a configuração de testes atualizada. Iniciar Run workflow na branch main;
não repetir a execução de um commit antigo. Instalar o APK como atualização.
