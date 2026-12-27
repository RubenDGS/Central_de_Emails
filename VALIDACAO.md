# Validação da v0.9.14 — 12/12/2026

- Compilação completa debug e release: BUILD SUCCESSFUL.
- Verificação final repetida depois das últimas alterações: BUILD SUCCESSFUL.
- 19 testes Kotlin aprovados: 8 notificações, 5 nomes seguros de anexos e 6
  cenários de isolamento/reutilização das sessões SAPO.
- 11 testes JavaScript aprovados, incluindo ciclos de atualização/eventos push
  sem alterar o email aberto, a seleção ou o rascunho do modelo simulado.
- XML, YAML e integridade CRC do ZIP verificados; sem recursos duplicados.
- API de origem do monitor: contexto de navegação/segundo plano comunicado
  nativamente. Na dúvida ou sem resposta, a página é sempre tratada como navegação.
- Contextos de login por conta e identificador pt.caixa6 preservados.
- GmailPanel, seletor de anexos e PNG original do ícone comparados byte a byte
  com a v0.9.13: preservados.
- Ícone adaptativo: inset aumentado de 8dp para 18dp; área exterior vermelha
  ajustada. O XML compilado do APK foi verificado (18dp).
- APK release: versão 0.9.14, código 25; assinatura local de teste verificada.
  O APK final do utilizador é assinado no GitHub com os secrets existentes.

A recuperação automática da interface baseada na ausência de contagens foi
removida. A página de navegação carrega inicialmente uma única vez por sessão.
Apenas o comando manual «Atualizar esta conta», no menu de pressão prolongada
do separador SAPO, pede uma atualização explícita. Os links que o utilizador
abre continuam a poder navegar normalmente.

Os ciclos do WorkManager utilizam páginas distintas e nunca as páginas de
navegação. Partilham o contexto autenticado da mesma conta. A cache de identidades
JavaScript é agora por separador (sessionStorage), sem escrita na área partilhada
do webmail. O diário Android de mensagens já notificadas mantém-se persistente.

Os testes de estado usam modelos simulados, não uma sessão SAPO autenticada.
Não foram feitos testes de interface num telemóvel físico. Confirmar no dispositivo:
ler um email e aguardar; selecionar várias mensagens e aguardar; apagar; escrever
um rascunho; trocar de conta e regressar; anexar ficheiros; e observar o ícone.

## Correção dos testes — 27/12/2026

- Reproduzida a falha no teste de mensagens sem Message-ID: a resposta ainda
  não existia quando a asserção era executada.
- A espera inicial verifica agora a receção das duas respostas (Entrada e Spam),
  com limite de cinco segundos. As verificações periódicas são aguardadas.
- Acrescentado um teste com cálculo de hash deliberadamente atrasado.
- Node v22.24.0: 50 execuções consecutivas, 600 testes aprovados, zero falhas.
- Node v24.24.0: 12 testes aprovados. Nenhum teste foi removido ou ignorado.
- Todos os ficheiros app/ são idênticos byte a byte aos do pacote v0.9.14 anterior.
  Não foi repetida a compilação Android nesta revisão exclusiva de testes.
  Os resultados de compilação acima referem-se à validação de 12/12/2026.
- Projeto completo e integridade CRC do ZIP verificados.

Aplicar a pasta tests na raiz do repositório, guardar o commit e iniciar uma
execução nova na branch main. Re-run de uma execução antiga usa o código antigo.
