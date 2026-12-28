# Validação da v0.9.18 — 28/12/2026

## Resultado e âmbito

Projeto completo com as correções dos contadores da v0.9.17 e novas correções
no percurso das notificações SAPO. Identificador pt.caixa6, versão 0.9.18,
código 29, extensão 1.8. Login, assinatura GitHub, ícone, anexos e leitor Gmail
mantidos. Não é preciso instalar a v0.9.17 antes desta atualização.

## Falhas corrigidas

- O adaptador anterior interrompia toda a pasta quando uma origem RFC falhava.
  Agora isola falhas por mensagem/pasta e comunica os IDs válidos, sinalizando
  explicitamente se um snapshot ainda está incompleto.
- As chegadas da Entrada e do Spam são publicadas antes das consultas às mensagens
  já lidas; a consulta adicional de mensagens lidas tem orçamento por ciclo.
- Registos indexados são considerados mesmo sem uma lista visual ordenada.
- Mensagens vistas como lidas mantêm essa referência local para não transformar
  uma alteração para não lida num email novo quando a origem volta a responder.
- Módulos/contexto nativo ainda indisponíveis são tentados novamente. Uma página
  de worker não é instalada definitivamente como página de navegação por falta
  de resposta inicial.
- O worker espera o ciclo correto da conta, com ambas as pastas verificadas e
  até 45 s por conta. Retirado o reload de 6,5 s que interrompia leituras lentas.
- Um token de outra conta/ciclo anterior não termina a verificação atual.
- SAPO e Gmail começam a verificar em paralelo; Gmail não aguarda a leitura SAPO.
- Retirado o agrupamento de alertas sem resumo. Alertas autónomos usam categoria
  EMAIL, o canal existente e o comando para abrir a conta de origem.
- Mantido o diário persistente: o mesmo email não volta a alertar em ciclos ou
  reinícios. O primeiro estado completo inicializa mensagens antigas em silêncio.
- Lixo rejeitado também na função final de entrega de alertas, além dos filtros
  da extensão. A contagem continua exclusiva da Entrada da própria conta.
- Quando permissões/canal estão bloqueados, há um aviso tocável para as definições
  Android. A app respeita as permissões e opções de som do utilizador.

## Reprodução com o cliente SAPO atual

Além dos mocks unitários, foi carregado localmente o bundle JavaScript público
atual do SAPO (cliente 7.2.5) num DOM de teste. Foram usados os controladores,
serviço HTTP e mapeadores reais desse bundle, com respostas HTTP/RFC simuladas,
sem autenticação nem dados das contas do utilizador.

No mesmo cenário (origem de uma mensagem antiga lida indisponível e chegada de
novos IDs em Entrada/Spam), o adaptador v0.9.17 falhou a verificação; a v0.9.18
publicou os novos IDs de ambas as pastas e o fim de ciclo correto. O bundle SAPO
não está redistribuído neste ZIP.

## Verificações finais

- Compilações completas debug/release: BUILD SUCCESSFUL; lint vital aprovado.
- 60 testes Kotlin aprovados: notificações/política 8; entrega real ao
  NotificationManager simulado 14 (sete cenários nas APIs 28 e 35); progresso
  de ciclos 4; contadores 6; sessões/contas 9; anexos 5; leitor Gmail 14.
- Testes de entrega verificam criação do alerta, categoria/canal, ausência de
  grupo sem resumo, título e PendingIntent da conta correta, ausência de
  repetições após ciclos/reinício, snapshots parciais, movimentos, Spam e Lixo.
- 42 testes JavaScript aprovados no Node v22.24.0 usado pelo workflow.
- 20 execuções consecutivas JavaScript: 840 testes aprovados, zero falhas.
- APK verificado: pt.caixa6, 0.9.18, código 29. Assinatura APK v2 verificada com
  chave exclusiva de teste; esta chave não é distribuída. A assinatura final
  continua a usar os secrets existentes do GitHub.
- Scripts finais comparados byte a byte com os recursos efetivamente no APK.
- XML e integridade CRC do ZIP verificados.
- Leitor Gmail, anexos SAPO, PNG do ícone, configuração de contas e workflow
  comparados com a versão anterior: preservados.

## Limites e utilização

Os testes Android executam um ambiente simulado em JVM; não foi testado um
telemóvel físico nem uma conta autenticada do utilizador. A validação real no
telemóvel continua a ser o teste final previsto para este projeto.

Em segundo plano mantém-se o WorkManager de 15 minutos, sujeito às restrições
de rede/bateria/agendamento do Android. Não foi implementado um serviço de push
instantâneo com a app encerrada, nem alteradas opções do sistema sem intervenção.

Carregar as pastas app e tests na raiz do GitHub, guardar um commit novo e iniciar
Run workflow na branch main. Instalar o APK como atualização, sem limpar dados.
Abrir as contas uma vez para reconciliar os valores guardados; verificar depois
a chegada de emails novos à Entrada e ao Spam, sem alertas do Lixo ou repetições.
Se aparecer o aviso de notificações desativadas, tocar para abrir as definições.
