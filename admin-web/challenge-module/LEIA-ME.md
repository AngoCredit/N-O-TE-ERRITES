# Não te errites — 1.5.3 (build 14)

Atualização cumulativa de 1.5.0/1.5.1/1.5.2. Mantém o motor clássico, geometria do tabuleiro,
voz, campanhas existentes e o módulo piloto do desafio. Não publica nem altera Firebase/Vercel.

## Instalação
Extrair ZIP e executar `python atualizar_efeitos.py` (pré-verificação) e depois
`python atualizar_efeitos.py --run`. Os caminhos de Android/admin predefinidos são
os mesmos usados anteriormente. O instalador protege os ficheiros por hash,
usa cópia de segurança, executa npm test/build e Gradle compileDebug/Release,
testDebugUnitTest, assembleDebug; verifica pacote, versão e assinatura.
Em caso de incompatibilidade ou falha, não substituir ficheiros à força.

## Dados interativos
- Tocar nos dados para lançar; depois tocar no dado pretendido.
- Quando existem dois dados legais, a escolha deve ser explícita.
- Apenas peões que podem usar aquele dado ficam destacados. Tocar num peão
  destacado executa a jogada diretamente, sem janela de seleção.
- Quando fica um único dado utilizável, ele é selecionado automaticamente.
  Dados consumidos e sem movimento legal aparecem esbatidos.
- Dados iguais são tratados como dois dados independentes. Os bónus dispõem
  de indicação própria e não consomem o dado normal.
- A seleção é local; não há escrita de seleção no Firestore. A jogada leva o
  índice exato do dado e continua sujeita à validação existente.
- A aparência é original: dados de face marfim com borda dourada e contraste;
  preserva o acabamento Bytekwanza e a animação de lançamento existente.

## Fotografias
- Perfis circulares maiores junto dos jogadores e do dado do jogador ativo.
- Salas clássicas online: escuta os documentos públicos dos membros da sala
  e volta a tentar automaticamente após falhas; liberta as escutas à saída.
- A alteração de fotografia é atómica nos perfis privado/público existentes.
- São suportadas fotos HTTPS Google (googleusercontent.com/ggpht.com) e fotos
  carregadas no jogo em JPEG, PNG ou WebP, limitadas a 65 000 caracteres.
  Mantém iniciais em caso de ausência, falha ou URL de outro domínio.
- No modo local, só usa a foto da conta autenticada se existir exatamente
  um jogador humano; os restantes dispõem de iniciais.
- Desafio: leitura separada a cada alteração de membros e até uma vez por
  minuto. A API usa os identificadores da sala já autenticada para ler os
  documentos públicos exatos no Firebase; devolve apenas a foto por cor,
  não disponibiliza UIDs, emails, tokens ou perfis privados. Sem novas regras
  ou permissões Firestore, sem armazenar fotos no Redis ou a cada poll.
  A atualização do backend é necessária para obter fotos dos adversários
  no desafio; com backend anterior/degradado, mostra as iniciais.

## Validação e limites
36 testes Node passaram (incluindo autorização e sanitização de fotos);
5 testes Android adicionais estão incluídos, ainda não executados aqui.
Pré-verificação nas referências 1.5.0 e 1.5.1 e reaplicação idempotente testadas.
A compilação e o teste visual em telemóvel requerem Android SDK e JDK no PC.
O instalador ainda não executou deployment nem alterou flags. O desafio
continua piloto; exige backend e CHALLENGE_PILOT_ENABLED=true, e ofertas
temporárias exigem CHALLENGE_TEST_GRANTS_ENABLED=true. Não inclui carteira
permanente, pagamentos ou resgate automático de campanhas. Não ativar antes
de validar backend e APK. Os modos anteriores permanecem separados.

## Teste em dispositivos
1. Testar uma partida clássica local, depois uma online com duas contas:
   rolar e escolher cada dado; confirmar apenas peões elegíveis ficam em destaque;
   confirmar o outro dado muda para o próximo movimento sem diálogo.
2. Testar duplas, um único dado legal, bónus de captura, peão na base e troca de turno.
3. Verificar fotos em retrato/paisagem para 2 e 4 jogadores. Alterar a fotografia
   noutro dispositivo; confirmar a atualização no clássico sem sair da sala.
4. Validar novo backend do desafio em ambiente controlado; testar foto Google,
   foto enviada, conta sem foto e acesso negado a não participantes.

# 1.5.3 (build 14) — Reações automáticas

Este pacote substitui a versão 1.5.2 e inclui todas as suas alterações. Aceita as
versões 1.5.0, 1.5.1 e 1.5.2 reconhecidas por hash. Executar agora
`python atualizar_efeitos.py` e, após a pré-verificação, `python atualizar_efeitos.py --run`.

- Captura: 😂 na casa do captor; 😭 na casa da vítima.
- Entrada no centro: 🌹 no centro do tabuleiro.
- Entrada de peão: ✨ na casa.
- Dupla válida: 😈; penalização ou falta de jogada legal: 😤.
- Oito segundos sem decisão: 🤔, uma vez por estado.
- Escudo: 🛡️ (desafio); vitória: 🏆.
- Os efeitos são visuais, com entrada, movimento e desaparecimento; não
  intercetam toques nem atribuem pontos, prémios ou alteram o motor.
- Modo clássico: comparação de estados; se saltarem transições no online,
  não é possível garantir a exibição de cada evento. Não inventa capturas
  quando a atribuição é ambígua. Modo desafio: eventos derivados do servidor,
  sequenciais, limitados aos oito lotes mais recentes e aos últimos 5 segundos.
  O backend atualizado é necessário para todas as reações no desafio.
- Sem marcas de água: nesta compilação as reações são emojis nativos
  animados, não os MP4 com a marca visível. Os MP4 originais não estão no
  pacote. Substituir as animações por ficheiros licenciados limpos quando forem
  entregues. Fumar não tem associação automática à jogabilidade.
- Validar captura dos dois lados, centro, duplas, perda de vez, modo local,
  online (duas contas), retrato/paisagem, toque nos dados e peças durante
  a animação, reconexão e vitória.
- 39 testes Node do módulo de desafio passaram, incluindo eventos novos.
  Seis testes unitários Android novos incluídos; a compilação Android e
  testes em telefones ainda não foram realizados neste ambiente.
- Este pacote não publica nada e não altera flags, regras, saldos ou Firebase.
