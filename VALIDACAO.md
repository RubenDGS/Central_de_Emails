# Validação da v0.9.20 — 30/12/2026

Projeto completo, identificador pt.caixa6, versão 0.9.20, código 31,
extensão SAPO 1.10. Login, contas, contexto autenticado, secrets de assinatura,
ícone e leitor Gmail mantêm a configuração da v0.9.19.

## Alterações

1. Pré-visualização de anexos SAPO numa sessão separada, no mesmo contexto da
   conta. O email não é substituído pelo documento. Há um botão nativo fixo
   Fechar anexo e voltar ao email, fora do HTML/PDF. Voltar do Android e tocar
   nos separadores também fecham o anexo. Fechar uma janela antiga não fecha uma
   pré-visualização posterior nem interfere com outra conta.
2. Fundo pastel original recuperado do histórico do próprio repositório, com as
   folhagens e cores originais. A imagem foi incluída sem alterações, com nome
   próprio em drawable-nodpi, e o recurso de fundo referencia essa imagem.
   Origem: commit e35fa6b9db579faf29d4a3f697d1365a706b4fa1,
   app/src/main/res/drawable/background_pastel.png.
3. A janela Selecionar pasta mantém a lista visível e evita foco/teclado
   automáticos na pesquisa. Tocar no campo permite escrever normalmente.
   Navegação explícita por teclado e toque de acessibilidade são suportados.
   A regra está limitada à pesquisa da janela de pastas; não altera a composição
   nem os contactos, não apaga a pesquisa e repõe o estado original ao fechar.

## Preservação

Os ficheiros native-bridge.js, content.js e page-bridge.js da v0.9.19 são
preservados byte a byte. A extensão acrescenta apenas folder-focus.js à lista de
scripts e atualiza a versão. As políticas e os testes dos contadores, diário de
mensagens e notificações mantêm-se, incluindo a exclusão do Lixo.

Não foram adicionadas permissões Android nem alterados os identificadores das
contas, o contexto dos logins ou as definições de assinatura GitHub. O visualizador
mantém o download e o tratamento de ficheiros já existentes na aplicação.

## Testes

- 56 testes JavaScript: transporte, contadores/notificações SAPO e 8 novos
  cenários da pesquisa de pastas. Incluem foco automático imediato, toque,
  reabertura, campos de contactos, readonly original, marcação minificada e Tab.
- 69 testes Kotlin: os 62 existentes e 7 cenários adicionais de propriedade das
  pré-visualizações e controlo nativo de fecho. A interface de fecho é testada
  nas APIs 28 e 35, incluindo um ecrã pequeno.

- Debug e release completos: BUILD SUCCESSFUL, incluindo lint vital.
- APK verificado: pt.caixa6, 0.9.20, código 31, minSdk 26 e targetSdk 35.
- Assinatura APK v2 validada com chave exclusiva dos testes. A chave não é
  distribuída. A compilação GitHub continua a usar os secrets existentes.
- Scripts finais comparados byte a byte com os incluídos no APK.
- A imagem original foi comparada píxel a píxel com o recurso compilado do APK.
- XML de recursos e integridade CRC do ZIP verificados.

## Decisão de apresentação

A pré-visualização tem uma GeckoSession própria, mantendo a sessão do email
intacta. A apresentação reutiliza o MESMO GeckoView que já troca as sessões
entre contas, para evitar duas superfícies de desenho concorrentes. Fechar o
anexo volta a associar a sessão original ao visualizador, sem carregar novamente
o endereço do email. O botão de fecho é nativo e está fora do documento.

Num ensaio de integração com GeckoView 137 real num emulador Android API 28,
um PDF sintético abriu numa sessão separada, com o cookie de autenticação de
ensaio preservado. O objeto da sessão original manteve-se. O APK de ensaio usa
x86_64 e uma página local; a versão entregue mantém arm64-v8a e o SAPO real.
Não são incluídos no ZIP a página, APK, permissões ou URLs adicionais do ensaio.

A repetição final dos gestos no emulador não foi contabilizada como teste
aprovado: a atualização do APK de ensaio excedeu o tempo limite e o lançador do
emulador apresentou bloqueios. A verificação do ficheiro instalado confirmou que
não era o APK de ensaio final. Não se atribuem a esse ensaio resultados sobre a
apresentação final. A compilação e os 125 testes automáticos finais passaram.

Os testes do controlo nativo de fecho executam as APIs 28/35 simuladas em JVM;
os testes de propriedade das sessões usam JUnit. A confirmação dos gestos e da apresentação
nas contas reais continua a ser feita no telemóvel do utilizador.

## Instalação

Carregar app e tests na raiz do mesmo repositório e guardar um commit novo.
Executar Actions → Compilar Central de Emails → Run workflow → main.
Não usar Re-run de um commit antigo. Extrair o artefacto e instalar app-release.apk
como atualização, sem desinstalar a app nem limpar dados.

As verificações em segundo plano continuam sujeitas ao agendamento e às opções
de rede/bateria do Android. Esta revisão não altera essa política. Os ensaios
locais usam dados sintéticos; a validação nas contas autenticadas do utilizador
continua a ser feita no telemóvel.
