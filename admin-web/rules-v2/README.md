# Não te errites — regras 1.5.0 (candidato isolado)

Este módulo de domínio não está ligado à aplicação Android, às APIs de
produção ou ao Firestore. A ramificação de desenvolvimento preserva a 1.4.1.
Executar `node --test match-policy.test.mjs` nesta pasta. São 15 testes unitários
da lógica pura; não cobrem autenticação, transações remotas nem interface.

## Proposta a confirmar
- FICHA: limite total de dois peões na casa de chegada (qualquer cor). F
  continua com regras atuais. Não substituir as regras de passagem/bloqueio.
- Três duplas consecutivas, não necessariamente com o mesmo valor, fazem perder
  a vez; com exatamente três peões na base o único peão avançado regressa à base.
  Peão já na meta nunca é penalizado. Se a regra de base for diferente, adaptar.
- Escolha de peça e dado: listar pares legais de peão e dado disponível; nunca
  aceitar um número arbitrário; consumir somente o dado escolhido, permitindo
  o outro movimento se legal. Bónus atuais mantidos.
- Tempo é dinheiro: desafio de quatro minutos, pontuação acumulada por avanço
  real, sem perda de pontos ao sofrer uma captura. Entrada 1 ponto (configurável),
  bónus efetivamente percorridos contam. Empate por defeito, com desempate
  opcional por peões chegados. O tempo é o do servidor, não o do telemóvel.
- Diamantes: 4, 8, 16, 32... por pessoa e partida; substituir o par de dados
  antes do primeiro movimento, sem bónus pendente. Não cobrar se insuficiente.
  Os lançamentos repetidos só alteram a sequência de duplas após aceitação.
- Chapéu da bruxinha: consome um item; escudo de uma peça própria em jogo durante
  três jogadas próprias concluídas, não de outros jogadores. A definir se a
  jogada de ativação conta. O motor deve bloquear a captura da peça protegida
  e decidir a legalidade de aterragem, sem criar benefícios de captura.

## Integração necessária antes de disponibilizar a jogadores
1. Nova versão de protocolo de partida: clientes antigos não entram numa sala
   nova. Preservar salas clássicas atuais, evitar misturar regras diferentes.
2. Mover lançamentos, validação de movimentos, capturas, progressos, pontuação
   e finalização do novo modo para uma API de jogo autenticada. O jogo online
   atual calcula dados no cliente e escreve estado no Firestore. Isso não é
   suficiente para controlar bens digitais pagos. A RNG é do servidor.
3. Cada ação recebe um identificador único, revisão anterior da partida e
   intenção (jogar dado, mover peão, repetir dados, proteger). O servidor deriva
   membro/turno, regras, saldo, tempo e dados do armazenamento autorizado; nunca
   aceita estados, saldos, pontuações, dados ou decisões administrativas do
   cliente. A persistência da partida, do débito e do recibo de idempotência
   tem de ser atómica. Reenviar o mesmo ID devolve recibo, não volta a cobrar.
   As funções puras neste módulo não implementam essa transação.
4. Carteira de diamantes/chapéus separada das fichas de jogo. Ledger persistente
   de créditos/débitos, origem, jogador e data; sem saques, transferência,
   conversão a dinheiro ou prémios em dinheiro. Usar uma identidade de backend
   com mínimo acesso necessário, não ampliar indiscriminadamente as credenciais
   de leitura que servem a Vercel. Regras negam escrita direta de clientes.
5. Painel: atribuição promocional por administrador verificado, confirmação de
   destinatário e quantidade, identificador único, motivo, auditoria, proteção
   contra abuso e repetição. Campanha gratuita pode ser reclamada uma única vez
   por jogador elegível e dentro da validade, em transação. Nenhum crédito real
   é efetuado por este candidato.
6. Google Play: bens digitais normalmente utilizam Play Billing. WhatsApp para
   suporte. Não direcionar a edição Play a pagamento externo sem programa
   elegível e habilitado. Uma eventual edição APK fora da Play exige fluxo e
   políticas próprios, sem atalhos dentro da edição Play.
7. Android: saldo/ícones visíveis, modal para escolher quantas casas e qual
   peça, contagem e pontuação reconciliadas com servidor, confirmação de custo
   antes de repetir dados, botão de chapéu com fumo verde estilizado e escudo
   luminoso indicando duração restante. Nunca animar vitória antes do resultado
   autorizado. Lidar com desconexão, corrida no limite de tempo e ações repetidas.
8. Testes em emulador e dispositivos: dois e quatro jogadores, clientes antigos,
   reconexão, contagem após captura, último segundo, simultaneidade, ataques
   de manipulação de saldo/pontuação e resgate repetido, saldo insuficiente,
   falha de rede após débito, auditoria e autorização. Sem deploy até validar.
