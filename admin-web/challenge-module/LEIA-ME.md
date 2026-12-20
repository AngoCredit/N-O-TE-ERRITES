# Não te errites 1.5.1 — build 12 — desafio privado

## Instalação local (Windows)
1. Extrair o ZIP para uma pasta nova em Downloads.
2. Executar `python atualizar_desafio.py` nessa pasta, para pré-verificação.
3. Executar `python atualizar_desafio.py --run` para aplicar, compilar e testar Android e servidor.
   O instalador utiliza por defeito os caminhos dos dois projetos já usados no PC.
   Pode fornecer `--game` e `--admin` para outros caminhos.
4. Instalar o APK DEBUG identificado no final (versão 1.5.1, build 12).
   Se a assinatura local diferir da aplicação instalada, não desinstalar sem verificar primeiro
   a possibilidade de perda de dados locais. O instalador não publica o APK nem configura produção.

A pré-verificação exige o motor 1.5.0 testado e a integração de campanhas no painel.
Se uma âncora não corresponder, enviar o erro; não substituir à força.
O instalador cria backup dos ficheiros alterados, executa os testes e reverte alterações em caso de falha.

## O que foi implementado
- Sala privada separada do modo clássico, 2 ou 4 jogadores; anfitrião escolhe a cor.
- Contagem autoritativa de 4 minutos, movimentos legais validados no servidor e pontos
  por casas efetivamente avançadas depois da saída da base; captura não apaga pontos.
- Desempate: número de peões na meta, depois a primeira chegada à meta dos empatados;
  se nenhum chegou, empate.
- Limite de dois peões nas fichas e casas F, penalização de três duplas consecutivas
  com exatamente três peões na base, seleção dos dados e dos peões.
- Diamantes de TESTE: repetir ambos os dados antes de mover; 4, 8, 16, 32... por partida.
- Chapéus de TESTE: proteger um peão por três jogadas próprias (incluindo a jogada
  em que se ativa; jogadas extra pertencem ao mesmo turno), com escudo verde.
- Painel Conteúdos: consultar sala pelo código e oferecer diamantes/chapéus temporários
  antes de iniciar, com confirmação e histórico limitado à sala.
- Cada jogador recebe 20 diamantes e 2 chapéus temporários iniciais. Não têm valor
  monetário, não são compráveis nem transferíveis.
- Entrar novamente pelo código mantém a sessão, o tempo e a pontuação.

## Backend e validação real
A rota POST /api/challenge utiliza o Firebase existente para autenticação e perfil
de jogo e o Upstash Redis existente para estado efémero e limites. Não muda as regras
Firestore ou as permissões IAM. O servidor exige os indicadores:
- CHALLENGE_PILOT_ENABLED=true (desativado por omissão)
- CHALLENGE_TEST_GRANTS_ENABLED=true (opcional; desativado por omissão)
- KV_REST_API_URL, KV_REST_API_TOKEN (integração já existente; não divulgar valores)

Não ativar os indicadores ou publicar até que a compilação local esteja validada e
o backend tenha sido revisto. Depois, validar em ambiente controlado: dois telemóveis
com o mesmo APK, contas distintas, sala privada, isolamento de outras contas,
repetição idempotente de pedido, captura, escudo, relógio após bloqueio e expiração.
Verificar que a rota permanece desativada quando a flag está desligada. Na partida
de teste, a pontuação é finalizada no servidor na primeira consulta após o prazo;
a contagem visual nunca reinicia. Os dados da sala expiram por TTL Redis.

34 testes Node passaram no ambiente de desenvolvimento (18 de políticas e 16 de
motor/handler/store, incluindo armazenamento simulado). A compilação Android local,
a integração real com Firebase/Redis e o deploy ainda precisam de validação.

## Fora desta versão piloto
Sem carteira permanente, compras via WhatsApp, resgates automáticos de campanhas,
créditos pagos ou atribuição persistente de prémios. O menu de campanhas visuais
existente permanece separado. O novo desafio não inclui voz/chat/espectadores
nem vitória por abandono aos 20 segundos; os modos clássicos são preservados.
Não se trata de AAB nem de publicação na Google Play.
