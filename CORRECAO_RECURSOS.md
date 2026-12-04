# Correção do conflito de recursos

Substituir os ficheiros pelos deste ZIP completo, incluindo `.github/workflows`.
O fundo usado pela aplicação passa a chamar-se `central_emails_background.xml`.
O workflow também resolve automaticamente o conflito entre os ficheiros antigos
`background_pastel.png` e `background_pastel.xml`, quando ambos existem no
repositório. Não é necessário eliminá-los manualmente no GitHub.

Validação desta correção: referências ao recurso atualizadas, XML analisado,
YAML sem chaves duplicadas e integridade do ZIP confirmada. Esta correção não
foi novamente compilada neste ambiente; a compilação será executada no GitHub.
As verificações descritas em VALIDACAO.md referem-se à base v0.9.11.
