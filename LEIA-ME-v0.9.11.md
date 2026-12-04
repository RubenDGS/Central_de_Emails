# Central de Emails — v0.9.11

Projeto Android completo, com `applicationId` e namespace `pt.caixa6`,
`versionCode` 22 e `versionName` 0.9.11.

## Colocar no GitHub e compilar

1. Extrair o ZIP e substituir os ficheiros do projeto no repositório existente.
   Incluir a pasta `.github`, o módulo `app`, os ficheiros Gradle da raiz e o wrapper.
2. Manter os quatro secrets já usados na compilação:
   `CENTRAL_KEYSTORE_B64`, `CENTRAL_KEYSTORE_PASSWORD`,
   `CENTRAL_KEY_ALIAS` e `CENTRAL_KEY_PASSWORD`.
3. Abrir **Actions → Compilar Central de Emails → Run workflow**.
4. Descarregar o artefacto **Central-de-Emails-release**, extrair o APK e instalar
   como atualização da aplicação existente. Não desinstalar nem limpar os dados.

A configuração de assinatura usa a mesma chave e os mesmos secrets da versão
anterior. Nenhuma chave privada é incluída neste ZIP. Os perfis Gecko, os dados
de autenticação, as contas, o OAuth Gmail e a configuração das assinaturas de
email mantêm os identificadores anteriores.

## Alterações implementadas

### SAPO

- Substituição do monitor baseado em linhas e contadores por uma integração
  com o modelo autenticado do SAPO v7, incluindo Caixa de Entrada e Spam.
- Identificação pela mensagem RFC (`Message-ID`), independente da pasta e do UID.
  Mensagens sem Message-ID usam um resumo SHA-256 do conteúdo RFC, excluindo
  cabeçalhos de estado mutáveis.
- Diário persistente de mensagens conhecidas, separado por conta, guardado antes
  da emissão da notificação. A primeira leitura estabelece a referência sem
  avisos sobre mensagens antigas. Marcar como não lido ou atualizar a lista não
  volta a notificar a mesma mensagem.
- As operações de mover, enviar para lixo, marcar Spam e retirar de Spam registam
  a identidade antes da transferência. A mudança de UID não é tratada como chegada.
- Pedidos com falha não são interpretados como uma caixa vazia. As notificações
  periódicas do próprio site não geram notificações Android.
- Reconhecimento corrigido de endereços escritos manualmente, incluindo correção
  das expressões regulares e preservação do email em destinatários com nome.
- Botão **↔** em cada destinatário, com escolha entre Para, Cc e Bcc. Usa os
  controlos de transferência do SAPO para atualizar os destinatários reais.
- Área do editor com deslocação vertical e altura limitada para acesso ao texto.
- Seletor de prioridade Alta/Normal/Baixa em HTML, ligado ao campo original do
  SAPO, evitando depender da janela nativa de seleção do GeckoView.

### Gmail

- Leitor em ecrã inteiro, com área de leitura independente e cabeçalho/anexos
  deslocáveis. Responder, Ações e Fechar continuam disponíveis.
- Recuperação de corpos de texto guardados separadamente pela API Gmail.
- Leitura da árvore MIME: alternativas não são duplicadas e partes sucessivas
  de mensagens multipart são conservadas. O texto simples também é reunido.
- Respeito pelo charset declarado e preservação do HTML, tabelas e assinaturas.
- Imagens CID convertidas em recursos internos, sem o limite artificial anterior
  de 2,8 milhões de caracteres. A substituição distingue IDs com prefixos iguais.
- Zoom, deslocação e abertura externa de hiperligações suportadas.
- Movimento para Entrada, Spam, Lixo e etiquetas pessoais. Ao mover entre etiquetas
  pessoais, a etiqueta de origem é retirada; aplicar etiqueta mantém a origem.

## Compilação e testes

O workflow executa os testes JavaScript e os testes de notificações Kotlin antes
de criar o APK release assinado. Os ficheiros Gradle da raiz e o wrapper estão
incluídos; não é necessário reconstruí-los a partir de uma versão anterior.

A validação realizada neste ambiente está descrita em `VALIDACAO.md`.
Os testes numa sessão autenticada SAPO/Gmail e num telemóvel físico serão feitos
pelo utilizador, conforme solicitado. Não foram usados os seus logins neste ambiente.

A integração SAPO corresponde ao cliente público v7.2.3 consultado durante esta
alteração. Depende dos controlos do webmail, podendo necessitar de adaptação se o
SAPO alterar a sua aplicação no futuro. A execução em segundo plano continua a
respeitar as restrições de energia e rede do Android.
