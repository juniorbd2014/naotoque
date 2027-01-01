# Como publicar o NãoToque na Play Store

Tudo o que o Play Console pede está nesta pasta ou descrito abaixo. Os itens marcados com
**[PREENCHER]** dependem de você.

## Arquivos desta pasta

| Arquivo | Para que serve |
|---|---|
| `NaoToque.aab` | Pacote do app, já assinado. É o arquivo que você envia. |
| `icone-512.png` | Ícone do app na loja (512 × 512). |
| `imagem-destaque-1024x500.png` | Recurso gráfico (imagem de destaque). |
| `politica-de-privacidade.html` | Política de privacidade. Precisa ser hospedada em um endereço público. |

Faltam as **capturas de tela** (mínimo 2, do celular): tire-as com o app instalado — tela
inicial, tela de configuração, cadeado aberto sobre um vídeo e teclado da senha.

## Passo a passo

1. **Criar a conta de desenvolvedor** em https://play.google.com/console (taxa única de
   US$ 25 e verificação de identidade).
2. **Hospedar a política de privacidade.** Preencha nome e e-mail no final do arquivo
   `politica-de-privacidade.html` e publique o texto em um endereço público. O jeito mais
   simples é o Google Sites: crie um site, cole o texto e publique. Guarde o endereço.
3. **Criar o app** no Console: nome `NãoToque`, idioma padrão Português (Brasil), tipo App,
   gratuito.
4. **Preencher "Conteúdo do app"** com as respostas da seção "Formulários" abaixo.
5. **Preencher a ficha da loja** com os textos da seção "Ficha da loja" e as imagens.
6. **Enviar o pacote:** Testar e lançar → Teste fechado → criar versão → enviar
   `NaoToque.aab`. Aceite a "Assinatura de apps do Google Play" quando for oferecida.
7. **Teste fechado obrigatório** (contas pessoais novas): pelo menos 12 testadores
   participando por 14 dias seguidos. Só depois o Console libera o pedido de produção.
8. **Pedir acesso à produção** e publicar.

## Ficha da loja

**Nome do app** (até 30 caracteres)

    NãoToque: bloqueio de toque

**Descrição breve** (até 80 caracteres)

    Trave o toque da tela e deixe o vídeo passando. Só destrava com senha.

**Descrição completa**

    O NãoToque trava o toque da tela sem esconder o que está passando. O vídeo continua,
    mas ninguém consegue trocar, pausar, sair ou mexer em mais nada.

    Ideal para deixar uma criança assistindo a um vídeo sem que ela saia do app, para
    mostrar fotos sem que alguém deslize para as outras, ou para evitar toques acidentais.

    COMO FUNCIONA
    • Toque em "NÃO TOQUE": um cadeado aberto aparece no canto da tela.
    • Abra o vídeo ou o app que deve ficar aparecendo.
    • Toque no cadeado: ele se fecha e o toque da tela é desativado.
    • Para voltar a mexer, toque no cadeado e informe a senha.

    RECURSOS
    • Bloqueio por cima de qualquer app.
    • Tela preta programada: defina por quantos minutos a tela fica visível; depois ela
      escurece e o toque continua bloqueado.
    • Desbloqueio com a senha do próprio celular (PIN, padrão ou digital) ou com uma senha
      própria do NãoToque.
    • Atalho nas Configurações rápidas para abrir o cadeado sem sair do app atual.
    • Botão para abrir o menu de desligar do celular.
    • Links permitidos: cadastre os sites que continuam abertos com o cadeado fechado; o
      NãoToque os abre em um navegador próprio e recusa qualquer outro endereço.
    • Sem anúncios e sem coleta de dados. A internet só é usada para abrir os links que
      você permitir.

    USO DA API DE ACESSIBILIDADE
    O NãoToque usa a API de Acessibilidade do Android (AccessibilityService) para mostrar o
    cadeado e a camada que bloqueia os toques por cima de outros apps, para abrir o menu de
    desligar do sistema e para saber qual app passou para a frente enquanto a senha do
    celular é pedida. O app não lê o conteúdo da tela, não registra o que você digita e não
    coleta nem compartilha nenhum dado. O serviço só é ativado com o seu consentimento.

    OBSERVAÇÕES
    • Desligar ou reiniciar o celular remove o bloqueio.
    • Em celulares com navegação por gestos, o gesto de voltar/início ainda pode fechar o
      vídeo (o toque continua bloqueado). Para bloqueio total, use a navegação com 3 botões.
    • Os botões físicos (volume e energia) continuam funcionando.

**Categoria:** Ferramentas
**Tags sugeridas:** controle parental, utilitários
**E-mail de contato:** [PREENCHER]

## Formulários ("Conteúdo do app")

**Política de privacidade:** o endereço público do passo 2.

**Acesso ao app:** todas as funções estão disponíveis sem acesso especial (não há login).

**Anúncios:** não contém anúncios.

**Classificação de conteúdo:** categoria Utilitário; responda "não" a todas as perguntas
sobre violência, sexo, drogas, jogos de azar e interação entre usuários.

**Público-alvo:** 18 anos ou mais. O app é usado por adultos (pais e responsáveis); marcar
faixas infantis ativa a política de Famílias, com exigências extras.

**Segurança dos dados:**
- O app coleta ou compartilha dados de usuários? **Não.**

**Declaração da API de Acessibilidade** (aparece porque o app tem um AccessibilityService):
- O app é uma ferramenta de acessibilidade? **Não** (`isAccessibilityTool` não é declarado).
- Finalidade — texto sugerido:

      O NãoToque é um bloqueador de toque. Ele usa o AccessibilityService para exibir uma
      janela do tipo TYPE_ACCESSIBILITY_OVERLAY por cima de todos os apps, que consome os
      toques enquanto o conteúdo continua visível, e para executar a ação global
      GLOBAL_ACTION_POWER_DIALOG a pedido do usuário. O serviço também recebe eventos
      TYPE_WINDOW_STATE_CHANGED apenas para refazer o bloqueio se outro app vier para a
      frente enquanto a senha do dispositivo é solicitada. Nenhum conteúdo de tela é lido
      (canRetrieveWindowContent = false) e nenhum dado é coletado, armazenado ou transmitido.
      Antes de ativar o serviço, o app mostra um aviso destacado e exige o toque em
      "Concordo".

- **Vídeo obrigatório:** grave a tela do celular mostrando, nesta ordem: abrir o app →
  tocar no aviso amarelo → o aviso "Uso do serviço de acessibilidade" → tocar em "Concordo"
  → ativar o serviço → voltar ao app → tocar em "NÃO TOQUE" → fechar o cadeado sobre um
  vídeo → destravar com a senha. Envie como vídeo não listado no YouTube e cole o link.

## Chave de assinatura — guarde uma cópia

O pacote é assinado com uma chave de envio criada neste computador:

    C:\Users\<seu usuário>\.naotoque\upload-keystore.jks
    C:\Users\<seu usuário>\.naotoque\keystore.properties   (contém a senha)

Ela fica fora do Google Drive de propósito. **Faça uma cópia desses dois arquivos em um
lugar seguro** (pendrive ou gerenciador de senhas): sem eles não é possível enviar
atualizações. Se forem perdidos, dá para pedir ao suporte do Google Play a troca da chave
de envio, desde que a "Assinatura de apps do Google Play" esteja ativa.

## Atualizações futuras

Antes de gerar um novo pacote, aumente `versionCode` e `versionName` em
`app/build.gradle.kts` (a Play Store recusa um `versionCode` repetido). O comando
`bundleRelease` do Gradle gera o pacote e copia para esta pasta como `NaoToque.aab`.
