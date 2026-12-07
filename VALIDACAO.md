# Validação da v0.9.13 — 07/12/2026

- Compilação completa debug e release: BUILD SUCCESSFUL.
- 13 testes Kotlin aprovados: 8 notificações e 5 nomes seguros de anexos.
- 8 testes JavaScript da integração SAPO aprovados.
- Compilação release realizada com chave temporária de validação, não incluída.
  O workflow GitHub continua a usar os secrets da assinatura do utilizador.
- Identificador pt.caixa6, versão 0.9.13, código 24.
- PNG original do ícone, manifesto, configuração OAuth e GmailPanel preservados.
- Recursos XML analisados, sem nomes de recursos duplicados por pasta.
- Workflow YAML verificado sem chaves repetidas; integridade CRC do ZIP verificada.

A assinatura API FilePrompt foi verificada no código-fonte da versão exata do
GeckoView usada: 137.0.20250314092052. Essa versão não resolve corretamente muitos
URIs content:// porque procura a coluna _data. A correção copia os ficheiros
escolhidos pelo utilizador para a cache privada e devolve URIs file:// ao Gecko.

A revisão também protege a sessão do SAPO contra atualizações automáticas
quando o seletor está aberto ou as cópias estão a ser preparadas. Seleção simples,
múltipla, cancelamento e falhas de leitura têm tratamento explícito.

Não foram executados testes de interface com sessões autenticadas nem num
telemóvel físico. Confirmar no dispositivo: PDF de Transferências, fotografia,
ficheiro do Drive, vários anexos e cancelamento. Verificar que o SAPO apresenta
a lista de anexos e que o email recebido contém os ficheiros enviados.
