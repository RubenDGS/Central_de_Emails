# Central de Emails — v0.9.20 — anexos, fundo e pesquisa de pastas

Projeto Android completo para carregar no repositório existente.
Identificador: **pt.caixa6**. Versão: **0.9.20**. Código de versão: **31**.

## Carregar no GitHub

1. Extrair o ZIP.
2. Na raiz do repositório existente, escolher **Add file → Upload files**.
3. Arrastar todo o conteúdo extraído, incluindo as pastas **.github**, **app**,
   **gradle**, **tests** e todos os ficheiros soltos. Não carregar o ZIP nem uma
   pasta adicional que contenha o projeto.
4. Guardar em **Commit changes** na branch **main**.
5. Abrir **Actions → Compilar Central de Emails → Run workflow → main**.
6. Quando a execução terminar com sucesso, abrir a execução e descarregar o
   artefacto **Central-de-Emails-release**.
7. Extrair o artefacto e instalar **app-release.apk** no telemóvel como atualização.

Não usar **Re-run** de uma execução antiga: essa opção usa o código do commit
antigo. Manter o mesmo repositório e os secrets da assinatura:

- CENTRAL_KEYSTORE_B64
- CENTRAL_KEYSTORE_PASSWORD
- CENTRAL_KEY_ALIAS
- CENTRAL_KEY_PASSWORD

A configuração da assinatura, os identificadores das contas e a autenticação
mantêm os valores anteriores. Não é necessário desinstalar a aplicação nem
limpar os seus dados. Nenhuma chave privada é distribuída com o projeto.

## Correções incluídas

- SAPO: monitorização de Entrada e Spam, identidade persistente por mensagem,
  controlo de repetições, reconhecimento de movimentos entre pastas, correções de
  destinatários, transferência Para/Cc/Bcc, deslocação no editor e prioridade.
- Gmail: leitor em ecrã inteiro, leitura MIME completa, corpos guardados pela API
  como anexos, charset, imagens CID, HTML, assinaturas, ligações e movimento entre
  pastas/etiquetas.
- Compilação: um único nome de workflow, projeto Gradle completo e fundo com nome
  exclusivo `central_emails_background.xml`. A compatibilidade no app/build.gradle
  resolve a presença simultânea dos dois fundos antigos caso sobre algum ficheiro
  de uma versão anterior no repositório.

Os resultados de validação deste pacote estão em **VALIDACAO.md**. Os testes
num telemóvel e com sessões SAPO/Gmail autenticadas são a validação funcional
final prevista para o utilizador. A integração SAPO acompanha o cliente web v7.2.5
analisado e poderá precisar de adaptação se o SAPO alterar o webmail.

## Anexos SAPO nesta revisão

O botão «Escolha um anexo» passa a usar o seletor de ficheiros do Android nas
contas SAPO. São suportadas seleção simples e múltipla, conforme o pedido do
webmail, e cancelamento. Os ficheiros escolhidos são copiados para uma pasta
privada temporária da app antes de serem entregues ao GeckoView, para suportar
Fotos, Transferências e fornecedores como o Google Drive. A cópia não altera o
ficheiro original e preserva o nome sempre que o fornecedor o disponibiliza.

Enquanto o seletor está aberto ou os anexos estão a ser preparados, a sessão
SAPO fica protegida de atualizações automáticas que poderiam perder a mensagem.
Cópias temporárias antigas são limpas depois de 48 horas quando a sessão é aberta.
Não são pedidas permissões gerais de acesso ao armazenamento.

O ícone vermelho com envelope branco já está incluído. Não é necessário instalar
a v0.9.12 antes desta atualização.

## Leitura e seleção estáveis na v0.9.14

- Retirado o temporizador de recuperação que recarregava a página visível quando
  o monitor demorava a comunicar, confundindo ausência de contagem com erro de rede.
- Cada conta mantém uma página de navegação própria. Voltar ao separador não
  carrega novamente a Caixa de Entrada.
- As verificações em segundo plano usam páginas distintas, no mesmo contexto de
  login. Não navegam nem recarregam a página onde o utilizador está a trabalhar.
- Na página de navegação, o monitor observa apenas os dados já existentes. Não
  solicita atualizações ao modelo que pudesse retirar seleções ou interromper
  a leitura/composição. Entrada e Spam continuam a ser verificados em segundo plano.
- Para atualizar manualmente: manter premido o separador da conta SAPO e escolher
  **Atualizar esta conta**. Essa é uma ação explícita que volta à Caixa de Entrada.
- Ícone com envelope menor e mais área vermelha, reutilizando o PNG original.

## Contadores SAPO na v0.9.17

Cada separador conta apenas os não lidos da Caixa de Entrada da respetiva conta.
O Lixo, Enviados, Rascunhos e Spam não são somados a esse número.
As notificações continuam limitadas a emails novos na Entrada e no Spam.
Mensagens no Lixo não geram notificações.

A extensão lê agora diretamente o contador do link exato da Caixa de Entrada no
menu do SAPO. Não usa a pasta atualmente aberta nem soma os contadores do menu.
Só aceita o menu principal completo; a ausência do contador nesse link significa
zero. Não interpreta uma página de login ou marcação incompleta como caixa vazia.
Esta leitura é independente dos módulos internos e da identificação RFC das mensagens.

O menu da página de navegação tem prioridade enquanto estiver a comunicar. As
consultas em segundo plano retomam a atualização quando essa página deixa de
comunicar. A origem de cada mensagem é validada pela sessão real da conta,
incluindo no registo de notificações; não é escolhida pelo separador selecionado.

Depois de instalar como atualização, abrir uma vez Rita SAPO e Leonor SAPO para
atualizar as contagens antigas guardadas. Não é necessário apagar mensagens,
desinstalar a app nem limpar dados.

## Notificações SAPO na v0.9.18

- A falha ao consultar uma mensagem antiga/lida não interrompe os emails novos
  da mesma pasta nem os da outra pasta monitorizada.
- Emails não lidos são identificados primeiro. A consulta de mensagens antigas
  tem orçamento limitado e ocorre depois da publicação da Entrada e do Spam.
- Registos indexados são considerados mesmo sem uma lista visual ordenada.
- Atualizações parciais preservam os IDs válidos, sem apagar o diário persistente
  nem transformar uma falha de rede numa pasta vazia.
- O monitor repete a ligação se o contexto nativo/módulos SAPO ainda não estiverem
  prontos; não classifica definitivamente uma página de segundo plano como página visível.
- O trabalho em segundo plano espera pelo fim do ciclo correto de ambas as pastas,
  até 45 segundos por conta, sem o recarregamento prematuro de 6,5 segundos.
- Um ciclo de outra conta ou anterior não encerra a verificação atual.
- Gmail é verificado em paralelo para não esperar por uma verificação SAPO lenta.
- Alertas autónomos, com a conta correta e o comando para a abrir. Retirado o
  agrupamento sem resumo; a política persistente continua a impedir repetições.
- O Lixo não entra na contagem nem nas notificações, mesmo com emails não lidos.
- Se o Android bloquear as notificações/permissão/canal, aparece uma indicação
  tocável na app para abrir as definições correspondentes. A app respeita as
  opções de som, silêncio e permissões escolhidas no Android.

A verificação periódica em segundo plano mantém o WorkManager de 15 minutos,
sujeito à rede, bateria e agendamento do Android. Esta revisão não promete push
instantâneo com a aplicação encerrada. O primeiro estado válido inicializa os
emails antigos silenciosamente; as chegadas seguintes são notificadas uma vez.

Esta versão inclui todas as alterações anteriores; não é necessário instalar
separadamente a v0.9.17 antes desta atualização.

## Leitor Gmail na v0.9.16

- Margens automáticas para as barras de estado/navegação, recortes do ecrã e teclado.
- Voltar e Ações sempre visíveis no topo, fora do HTML do email.
- Responder numa área fixa inferior, acima da navegação do Android.
- Botões com contraste explícito, usando o tema da própria janela do leitor.
- Cabeçalho e anexos com deslocação própria e altura limitada; a altura adapta-se
  em ecrãs baixos/na horizontal para preservar a leitura da mensagem.
- Mantidos o conteúdo completo, imagens, HTML, assinaturas, hiperligações,
  anexos e ações de mover/aplicar etiquetas, responder e reencaminhar.
- Mantida a correção do contador SAPO da v0.9.15.

## Aplicar esta atualização

1. Extrair este ZIP completo.
2. No GitHub, na raiz do repositório, carregar as pastas **app** e **tests**.
   Devem ficar ao mesmo nível. Aceitar a substituição dos ficheiros existentes.
3. Guardar o commit na branch **main**.
4. Abrir **Actions → Compilar Central de Emails → Run workflow → main**.
   Não usar Re-run de um commit antigo.
5. Instalar o APK como atualização, sem desinstalar a app nem limpar dados.

O workflow existente pode manter-se; as pastas e ficheiros ocultos do projeto
estão incluídos no ZIP completo, mas não é necessário recarregá-los se a
compilação anterior já funcionou.


## Ligação SAPO na v0.9.19

O monitor passa a usar uma ligação persistente ao Android com confirmação de
cada pedido. Uma resposta que fique pendente tem um limite de espera; a ligação
é refeita no pedido seguinte. A primeira navegação espera pela instalação da
extensão e pelo registo do recetor Android. A extensão começa em document_end, sem esperar
por imagens ou publicidade que mantenham o carregamento da página pendente.

Cada mensagem continua associada à sessão real da conta. O contador usa apenas
a Entrada; o Lixo não entra na contagem nem nas notificações. Os emails novos
da Entrada e do Spam mantêm o diário que evita repetições.

Para consultar o estado: manter premido o separador SAPO e escolher
**Estado da conta**. A janela mostra a versão instalada, ligações ativas, último
contacto, última contagem confirmada e última notificação. A consulta não
recarrega a página. O estado não inclui passwords, conteúdo dos emails, tokens
ou identificadores de mensagens.

Esta revisão inclui todas as alterações anteriores. Instalar o APK como
atualização, sem desinstalar a app nem limpar dados. Não é necessário instalar
as versões intermédias.


## Anexos e apresentação na v0.9.20

- As novas janelas internas do SAPO (incluindo pré-visualizações de anexos) usam
  uma página separada com o mesmo contexto autenticado da conta. O email original
  continua aberto, com o seu estado e posição preservados.
- Botão nativo fixo **Fechar anexo e voltar ao email**, acima do documento.
  O botão Voltar do Android também fecha a pré-visualização. Tocar num separador
  fecha o anexo antes de mostrar a conta, incluindo o separador da própria conta.
- Download continua disponível no visualizador; as respostas de download mantêm
  o tratamento Android já existente.
- Fundo pastel original recuperado do histórico do próprio repositório, com as
  folhagens e cores originais. A imagem está incluída como recurso próprio com
  nome único, sem depender de ficheiros antigos que tenham ficado no GitHub.
- Ao escolher Mover, a janela Selecionar pasta mostra a lista sem abrir o teclado.
  Tocar em Pesquisar ativa normalmente a escrita. A pesquisa de contactos e os
  campos da composição de emails não são alterados por esta regra.

Esta versão inclui a ligação SAPO e as políticas da v0.9.19. Carregar app e tests,
compilar num commit novo e instalar como atualização, sem limpar dados.
