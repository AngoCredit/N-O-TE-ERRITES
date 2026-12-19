# Não te errites — módulo de campanhas 1.4.0 (candidato)

O Android desta branch já contém o leitor de campanhas no lobby. Este diretório conserva o módulo do painel Vercel e um instalador incremental para a instalação local existente. Não é uma cópia integral do painel; não inclui tokens, configurações Firebase privadas nem chaves.

## Instalar e validar

No Windows, usar o checkout de `release/android-1.4.0`, com as configurações locais e assinatura debug existentes. Não copiar esses ficheiros para o repositório.

Na raiz desse checkout, em PowerShell:

```powershell
python "admin-web\campaign-module\instalar_campanhas.py"
python "admin-web\campaign-module\instalar_campanhas.py" --run --stage
```

Se estiveres a utilizar uma pasta Android diferente da original, indicar `--game "CAMINHO_DO_CHECKOUT"`. A pasta padrão do painel é a instalação existente em Documents; usar `--admin` se for diferente. O instalador verifica as âncoras locais, guarda uma cópia de segurança, executa testes do painel e compila/testa o Android. Não modifica regras Firestore, voz, FCM, contas ou saldos.

O staging utiliza variáveis e Redis de produção, sem substituir o domínio público. Validar a página Conteúdos e o feed público, criar somente rascunhos e verificar os demais módulos. O APK lê o domínio estável, por isso o teste final em dois telemóveis exige a promoção do servidor após validar o staging.

## Comportamento

- Eventos, comunicados, novidades e anúncios de prémios virtuais, com horários UTC, tema, ícone, prioridade, imagem opcional comprimida e pré-visualização.
- Rascunho, publicação, pausa, arquivo e histórico, protegidos pela autorização administrativa e revisão atómica do catálogo.
- Feed público apenas de campanhas ativas. Até quatro em simultâneo; consulta aproximadamente a cada minuto enquanto o lobby está visível.
- Avisos visuais dentro do jogo, sem interromper uma partida. Sem push de campanhas fora da aplicação. Sem crédito automático de fichas. Não publicar informação privada em campanhas.

11 testes unitários Node passaram. A compilação Android e a integração com o painel real ainda necessitam de validação. Não promover automaticamente o candidato nem alterar a branch main.

Para ativação em produção após os testes, configurar `CAMPAIGNS_ENABLED=true` no ambiente Production da Vercel, promover o deployment de staging validado e verificar `https://bytekwanzagame1admin.vercel.app/api/campaigns`. Instalar e validar o APK 1.4.0 nos dispositivos antes de publicar o seu link de download. Se houver falha, restaurar o deployment anterior na Vercel.
