# Mobile Browser Connect — protótipo 0.2

Controle de um navegador Android a partir de uma página HTML hospedada pelo próprio aplicativo. Não é um proxy de rede, não modifica as configurações do PC e não garante compatibilidade com todos os sites ou VPNs.

## Gerar APK via GitHub

1. Crie um repositório privado novo no GitHub e envie o conteúdo deste ZIP (incluindo a pasta oculta `.github`, na raiz do repositório). No Codespaces, também é possível extrair e copiar todos os arquivos com `cp -a`.
2. Abra Actions > Gerar APK > Run workflow (ou aguarde a execução acionada pelo primeiro push).
3. Ao concluir com sucesso, abra a execução e baixe o artefato MobileBrowserConnect-APK-v0.2. Extraia o ZIP do artefato para obter app-debug.apk.
4. Instale o APK no seu Android pessoal (Android 8.0 ou posterior). Autorize a instalação apenas se você confiar no código e reverta a permissão de instalação de fontes desconhecidas após instalar.

## Atualizar o aplicativo

O identificador do app é o mesmo da versão 0.1. Se o APK de debug gerado pelo GitHub tiver assinatura diferente, desinstale a versão anterior antes de instalar a nova (isso apaga seus dados locais).

## Primeiro teste (rede própria e autorizada)

1. Conecte celular e PC à mesma rede privada de teste. Mantenha o app de VPN no celular, se permitido pela rede e pelas políticas aplicáveis. Não altere controles de segurança corporativos.
2. Abra o aplicativo e toque em Iniciar conexão local. Escolha o IP local listado e confirme o aviso.
3. Digite no navegador do PC o endereço completo mostrado no celular, inclusive a parte após #. O próprio Android serve o HTML. O arquivo HTML separado é apenas um atalho opcional para abrir esse endereço.
4. Abra https://example.com. Clique na imagem e teste os botões de voltar, atualizar, rolar e digitar texto comum. Compare o site com o celular.
5. Para finalizar, toque em Encerrar conexão no celular. Use Copiar endereço ou Compartilhar para transferir o endereço completo a um dispositivo próprio e autorizado. Ao sair da tela, a captura e os comandos remotos são suspensos; o mesmo código permanece válido por até 90 segundos e a sessão retoma quando o aplicativo volta à tela. Se o prazo expirar ou o Android encerrar o processo, inicie nova conexão. A tela fica ligada enquanto a conexão estiver ativa.

## Limitações e segurança

- Versão 0.2 experimental, sem compilação nem teste em dispositivo neste ambiente. O workflow usa a configuração do SDK que compilou a versão 0.1 com sucesso. GitHub Actions contém a configuração de build, não a garantia de sucesso.
- A comunicação celular-PC usa HTTP local, sem criptografia. O token aleatório limita acesso casual mas não impede interceptação por terceiros na rede. Não acesse contas, senhas, mensagens, dados corporativos ou pessoais nesta versão. Não exponha a porta à internet, nem faça redirecionamento de portas.
- A captura é de uma WebView visível e atualiza em intervalos, não um vídeo fluido. Alguns sites podem impedir acesso via WebView ou abrir pop-ups não suportados. Somente HTTPS para os sites de destino. Não há upload de arquivos, áudio, vídeo fluido, downloads, teclado completo ou login garantido.
- O app usa a rota de rede que o Android fornece. Se a VPN excluir o aplicativo, bloquear a LAN ou não permitir o tráfego, a conexão pode não funcionar. Redes com isolamento de clientes também podem impedir acesso ao endereço. Use apenas redes e dispositivos em que essa comunicação esteja autorizada.
- A próxima etapa antes de qualquer uso real é validar a compilação, testar em rede própria e implementar transporte criptografado e autenticação robusta. O protótipo não deve ser usado para contornar bloqueios de uma rede ou computador administrado sem autorização da TI.
