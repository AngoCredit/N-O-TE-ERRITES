# Não te errites — 1.5.4 (build 15)

Atualização cumulativa de 1.5.0/1.5.1/1.5.2/1.5.3. Mantém o motor clássico, geometria do tabuleiro,
voz, campanhas existentes e o módulo piloto do desafio. Não publica nem altera Firebase/Vercel.

## Instalação
Extrair ZIP e executar `python atualizar_emojis.py` (pré-verificação) e depois
`python atualizar_emojis.py --run`. Os caminhos de Android/admin predefinidos são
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
Na base 1.5.2, 36 testes Node passaram (incluindo autorização e sanitização de fotos);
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

## 1.5.4 (build 15) — Emojis originais da Bytekwanza

Esta atualização mantém os eventos de 1.5.3 e substitui os emojis provisórios
pelos 10 desenhos animados fornecidos pelo criador em emojis_pack.zip.
Aceita as versões de 1.5.0 (11) a 1.5.4 (15) reconhecidas por hash.

| Evento | Animação | Duração original | Local |
|---|---|---|---|
| Captura | riso | 1,6 s | Casa de quem captura |
| Peão capturado | choro | 1,8 s | Casa da vítima |
| Chegada à meta | flor | 2,0 s | Centro do tabuleiro |
| Dupla válida | diabo | 1,6 s | Casa do jogador |
| Sem jogada ou penalização | irritado | 1,4 s | Casa do jogador |
| Oito segundos sem decisão | pensativo | 2,0 s | Casa do jogador |
| Entrada de peão | celebracao | 1,5 s | Casa do jogador |
| Ativação de proteção (desafio) | superpoder + escudo | 1,8 s + 1,6 s | Casa do jogador |
| Vitória | vitoria | 1,8 s | Resultado/vencedor |

- Todos os 342 fotogramas originais, a 20 FPS, foram convertidos para 10
  atlas WebP com células de 192 x 192, mantendo transparência e sequência.
  O tamanho original era 512 x 512; a redução técnica adequa-se à dimensão
  pequena do efeito na mesa e permite animar em Android API 24 ou superior
  sem bibliotecas novas. Não inclui vídeos ou marcas de água.
- Os atlas são locais, não exigem internet para reprodução. A descodificação
  corre fora da UI com cache de 16 MiB. Cada reação toca uma vez e desaparece;
  se chegar uma nova reação na mesma casa, substitui a anterior, sem bloquear
  toques nas peças ou nos dados. Emojis nativos são reserva apenas se um
  recurso local não puder ser descodificado.
- A animação de proteção é disparada quando o servidor confirma a ação,
  sem mudar a duração efetiva do escudo (três jogadas próprias).
- Modo clássico: comparação de estados; se saltarem transições no online,
  não é possível garantir a exibição de cada evento. Não inventa capturas
  quando a atribuição é ambígua. Modo desafio: eventos derivados do servidor,
  sequenciais, limitados aos oito lotes mais recentes e aos últimos 5 segundos.
  O backend 1.5.3 ou posterior é necessário para todas as reações no desafio.
- São reações automáticas; não altera o seletor de emojis manuais do chat,
  o motor do jogo, regras Firestore, saldos, campanhas, ou a voz.

### Verificação

- 39 testes Node do módulo de desafio passaram.
- Os 10 atlas foram validados: número de células, todos os fotogramas,
  tempo de 50 ms e preservação da transparência.
- Três testes Kotlin adicionais (mapeamento, tempo e sequência do escudo)
  foram incluídos, além dos seis testes de reações da 1.5.3.
  A compilação Android e teste em telefones ainda são necessários.
- Testar captura em ambos os lados, chegada ao centro, entrada, dupla,
  penalização, pensamento, proteção e vitória, em retrato/paisagem;
  verificar que as peças continuam selecionáveis durante o efeito.
- Não publica e não altera flags. O instalador gera um APK debug para teste.
