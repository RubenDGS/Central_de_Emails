# Validação da v0.9.19 — 28/12/2026

## Âmbito

Projeto completo. Identificador pt.caixa6, versão 0.9.19, código 30,
extensão SAPO 1.9. Mantém contas, contextos de login, configuração da assinatura
GitHub, ícone, anexos SAPO e leitor Gmail das versões anteriores.

A v0.9.18 publicada no GitHub foi comparada com o pacote entregue: os ficheiros
verificados coincidem. A presente revisão não parte da hipótese de upload errado.
A causa exata da falha no telemóvel ainda não foi observada diretamente.

## Alterações nesta revisão

- Ligação persistente connectNative entre a extensão e o Android, em vez de
  depender exclusivamente de pedidos sendNativeMessage isolados.
- Cada pedido tem ID e confirmação de receção. Uma resposta que nunca chega
  termina por timeout, liberta pedidos pendentes e permite nova ligação.
- Respostas tardias de uma ligação antiga não resolvem pedidos da ligação nova.
- Receção Android ligada à sessão real da conta e ao documento principal;
  o separador selecionado não determina a origem da mensagem.
- Início da extensão em document_end, sem esperar por imagens/publicidade que
  mantenham o carregamento global da página pendente.
- Primeira navegação e páginas de verificação aguardam a instalação da extensão
  e o registo do recetor Android. Não há reload automático da página de leitura.
- Estado da conta acessível mantendo premido um separador SAPO. Mostra versão,
  host, ligações ativas, último contacto, última contagem confirmada e último alerta.
  Não retém passwords, corpos de emails, endereços, tokens ou IDs de mensagens.

## Regras preservadas

O contador usa apenas os não lidos da Entrada da própria conta. Lixo, Enviados,
Rascunhos e Spam não são somados ao contador. As notificações usam apenas novas
identidades de mensagens na Entrada e no Spam, com diário persistente para evitar
repetições e alertas de movimentos. O Lixo é rejeitado também na entrega final.
O primeiro estado completo inicializa mensagens antigas em silêncio.

## Compilação e testes automáticos

- Debug e release completos: BUILD SUCCESSFUL, incluindo lint vital.
- 62 testes Kotlin aprovados: política de notificações 8; entrega ao Android
  simulado 14; progresso de verificações 4; contadores 6; sessões/contas 9;
  anexos 5; leitor Gmail 14; estado seguro da conta 2.
- 48 testes JavaScript aprovados: os 42 cenários existentes e 6 do novo transporte.
  Incluem resposta pendente indefinidamente, timeout, reconexão, desconexão,
  respostas tardias, confirmação de contagem e compatibilidade limitada por tempo.
- APK release verificado como pt.caixa6, 0.9.19, código 30. Assinatura APK v2
  validada com uma chave exclusiva dos testes, não distribuída neste ZIP.
  O APK final continua a usar os secrets de assinatura existentes no GitHub.
- Recursos JavaScript/manifest comparados byte a byte com os incluídos no APK.
- XML de recursos e integridade CRC do ZIP verificados.
- Ficheiros do leitor Gmail, anexos, PNG do ícone, contas, manifesto Android,
  dependências e workflow comparados com a v0.9.18: preservados, exceto a versão
  da aplicação. O identificador Android continua pt.caixa6.

## Integração com GeckoView real

Foi instalado um APK de ensaio num emulador Android API 28 com GeckoView 137,
a mesma versão do motor da aplicação, compilado para x86_64 para o emulador.
O ensaio usa uma página local com mensagens e controladores sintéticos. Não usa
contas, sessões autenticadas, credenciais nem conteúdo de emails do utilizador.
O APK de ensaio, a página local e as permissões adicionais de ensaio não são
incluídos no projeto entregue; a versão de produção mantém arm64-v8a e SAPO.

Resultados observados no Android e no GeckoView reais:

- Rita com Entrada 0 e Leonor com Entrada 1: contadores independentes corretos.
- Repetido após atualização do APK de ensaio e arranque com um contador antigo
  1 guardado na Rita. O estado confirmado da Entrada substituiu esse valor por
  0; a Leonor continuou independente. A navegação só começou após instalar a
  extensão e associar o recetor da sessão.
- Lixo com contador 161: não acrescentado a nenhum separador.
- Nova identidade na Entrada da Leonor: contador atualizado de 1 para 2.
- NotificationManager registou exatamente uma notificação da Leonor, categoria
  EMAIL, com a ação para abrir a conta de origem. Rita não notificou.
- Verificações seguintes não voltaram a notificar a mesma mensagem.
- A página continha uma imagem cujo pedido ficava pendente: o monitor comunicou
  sem aguardar o fim desse carregamento.

Este ensaio valida a ligação extensão/GeckoView/Android com dados sintéticos.
Não demonstra que a falha observada no SAPO autenticado do telemóvel esteja
resolvida. O estado da conta permite localizar essa falha sem outra versão
exclusivamente de diagnóstico.

## Instalação e verificação final

Carregar as pastas app e tests deste pacote na raiz do repositório, guardar um
commit novo e iniciar Run workflow na branch main. O pacote completo também
inclui o workflow e os ficheiros de raiz. Não usar Re-run de um commit antigo.

Instalar o APK como atualização, sem desinstalar a app nem limpar dados.
Abrir Rita SAPO e Leonor SAPO para reconciliar os contadores. Se persistir uma
contagem errada ou ausência de notificações, manter premido o separador dessa
conta, abrir Estado da conta e registar a informação apresentada.

O trabalho periódico mantém WorkManager de 15 minutos, sujeito à rede, bateria
e agendamento do Android. Não foi implementado push instantâneo com a aplicação
encerrada. Mantêm-se o aviso para permissões/canal bloqueados e as opções de
silêncio/som escolhidas no Android.
