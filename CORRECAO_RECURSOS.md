# Correção do conflito de fundos — revisão 2

O ZIP contém o projeto completo. A pasta app deve substituir a pasta app na raiz
do repositório, incluindo o seu build.gradle.

A compatibilidade com os ficheiros antigos está agora também no app/build.gradle.
Antes de o Android descobrir os recursos, o Gradle verifica se existem os dois
ficheiros antigos background_pastel.xml e background_pastel.png. Se ambos
existirem, elimina apenas o XML antigo no ambiente de compilação. O fundo atual
central_emails_background.xml mantém-se intacto. A correção não depende do
workflow atualizado nem exige apagar ficheiros manualmente no GitHub.

Após guardar os ficheiros, iniciar uma execução NOVA: Actions > Compilar Central
de Emails > Run workflow > main. Re-run de uma execução antiga usa o código
daquela execução e não incorpora os ficheiros acabados de carregar.

A correção não altera contas, autenticação, assinatura, identificador ou versão.
A validação desta revisão não inclui uma nova compilação Android completa.
VALIDACAO.md descreve os testes da base original v0.9.11.
