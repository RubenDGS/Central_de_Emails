# Central de Emails — v0.9.16 — leitor Gmail com menus acessíveis

Projeto Android completo para carregar no repositório existente.
Identificador: **pt.caixa6**. Versão: **0.9.16**. Código de versão: **27**.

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
final prevista para o utilizador. A integração SAPO acompanha o cliente web v7.2.3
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

## Contador SAPO na v0.9.15

O número no separador usa agora o total confirmado pelo servidor SAPO para a
Caixa de Entrada. Deixou de depender da identificação individual das mensagens
ou da parte da lista que está carregada. Um total zero é guardado e retira o
número do separador; falhas de rede não são interpretadas como caixa vazia.

A consulta das contagens usa o pedido de totais por pasta do próprio SAPO.
Não pede atualização da lista, não recarrega a página, não altera os emails nem
retira seleções. Respostas que o SAPO já recebe ao ler/apagar mensagens também
atualizam o contador. O Spam continua monitorizado para notificações, mas não
é somado ao número do separador, preservando o comportamento anterior.

Mantidos os anexos, o ícone com envelope menor e mais área vermelha, as contas,
o identificador pt.caixa6 e a configuração de assinatura do GitHub.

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
