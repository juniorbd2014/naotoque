# NãoToque

Aplicativo Android que trava o toque da tela sem esconder o que está passando. O vídeo
continua, mas ninguém consegue trocar, pausar, sair ou mexer em mais nada.

## Baixar e instalar

Baixe o `NaoToque.apk` da [última versão](../../releases/latest) e abra o arquivo no celular
(Android 7 ou mais novo). O passo a passo está em
[Como instalar o NaoToque.txt](Como%20instalar%20o%20NaoToque.txt).

Não existe versão para iPhone: o iOS não permite que um app bloqueie o toque sobre outros apps.
No iPhone, o recurso equivalente já vem no sistema: Ajustes → Acessibilidade → Acesso Guiado.

O Google Play Protect costuma bloquear a instalação, porque o app não vem da Play Store e usa o
serviço de acessibilidade para travar a tela. As instruções explicam como liberar.

## Como funciona

- Toque em **NÃO TOQUE**: um cadeado aberto aparece no canto da tela.
- Abra o vídeo ou o app que deve ficar aparecendo e toque no cadeado: ele se fecha e o toque é
  desativado.
- Para voltar a mexer, toque no cadeado e informe a senha (a do celular ou uma senha própria).
- Apagar e acender a tela não remove o bloqueio. Só a senha ou desligar/reiniciar o celular
  removem.

## Recursos

- Bloqueio por cima de qualquer app.
- Tela preta programada: depois de um tempo configurado a tela escurece e o toque continua
  bloqueado.
- Links permitidos: sites que continuam acessíveis com o cadeado fechado, em um navegador do
  próprio app. No YouTube, o link de um vídeo libera esse vídeo e o de uma playlist libera todos
  os vídeos dela.
- Atalho nas Configurações rápidas.
- Sem anúncios e sem coleta de dados.

## Privacidade

O app usa a API de Acessibilidade do Android apenas para mostrar a camada que bloqueia os toques
e abrir o menu de desligar. Ele não lê o conteúdo da tela e não coleta nenhum dado. Veja a
[política de privacidade](loja/politica-de-privacidade.html).

## Compilar

Projeto Gradle (Kotlin, sem bibliotecas externas). Com o Android SDK instalado:

    gradlew assembleDebug

O pacote de release precisa de uma chave de assinatura própria, configurada em
`<pasta do usuário>/.naotoque/keystore.properties`.
