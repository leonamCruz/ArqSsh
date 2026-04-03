# 🚀 ArquivosSSH

> Cliente **SSH / SFTP** com interface **JavaFX**, terminal interativo, dashboard de recursos do servidor, editor remoto e favoritos de comandos.

---

## 📌 Visão Geral

O **ArquivosSSH** é um gerenciador gráfico para acesso a servidores Linux via **SSH/SFTP**, inspirado em ferramentas como **FileZilla** e **WinSCP**, mas com recursos adicionais para administração:

- 📂 Navegação de arquivos local e remota
- 🔁 Upload e download por **drag and drop**
- 📝 Edição de arquivos remotos com salvamento automático no servidor
- 💻 Terminal embutido com suporte a aplicativos interativos como `btop`
- 📊 Dashboard com uso de **CPU, RAM e Disco**
- ⚡ Snippets de comandos favoritos com ordenação persistente
- 🗃️ Persistência local com **SQLite**

---

## ✨ Principais Recursos

### 🔐 Gerenciador de Conexões

- Lista conexões SSH salvas localmente
- Permite criar, editar, excluir e conectar com menu de contexto
- Suporta autenticação por:
  - 🔑 Senha
  - 🗝️ Chave privada SSH

### 📁 Navegação de Arquivos

- Painel esquerdo: arquivos locais
- Painel direito: arquivos remotos via SFTP
- Upload: arraste do painel local para o remoto
- Download: arraste do painel remoto para o local
- Exclusão de arquivos e diretórios remotos

### 📝 Editor Remoto

- Clique duplo em um arquivo remoto para editar
- O arquivo é baixado temporariamente
- Ao salvar, o upload é feito automaticamente substituindo o original
- Editor com **syntax highlighting** para extensões como:
  - `.java`
  - `.py`
  - `.conf`
  - `.cfg`
  - `.service`

### 💻 Terminal Embutido

- Terminal interativo real via canal `shell` do SSH
- Compatível com programas de tela cheia como:
  - `btop`
  - `htop`
  - `nano`
  - `vim`
  - `mc`

### 📊 Dashboard do Servidor

- Exibe uso de:
  - CPU
  - RAM
  - Disco
- Atualização automática configurável pelo usuário
- Intervalo salvo no banco SQLite

### ⚡ Snippets / Favoritos

- Criação, edição, execução e exclusão de comandos rápidos
- Reordenação por:
  - arrastar e soltar
  - botão para inverter a ordem
- Ordem persistida no banco

---

## 🧠 Como o Programa Funciona

## 1. Tela Inicial

Ao abrir o sistema, você vê o **Gerenciador de Conexões**.

Nele é possível:

- ➕ criar uma nova conexão
- ✏️ editar uma conexão existente
- 🗑️ excluir uma conexão
- 🔌 conectar ao servidor

Os dados ficam armazenados em **SQLite**.

## 2. Após Conectar

A aplicação abre a tela principal com:

- 📂 painel local
- 🌐 painel remoto
- 📊 dashboard de recursos
- 💻 aba de terminal
- ⚡ área de snippets

## 3. Edição Remota

Quando um arquivo remoto é aberto:

1. o arquivo é baixado para um diretório temporário
2. ele é carregado no editor interno
3. ao salvar, o programa faz upload automático
4. a listagem remota é atualizada

## 4. Persistência

As informações são salvas em banco SQLite local:

- conexões
- últimos diretórios visitados
- snippets favoritos
- intervalo de atualização do dashboard

---

## 🗂️ Estrutura do Projeto

```text
ArquivosSSH/
├── pom.xml
├── README.md
└── src/
    └── main/
        ├── java/top/lmix/arquivosssh/
        │   ├── controller/
        │   ├── model/
        │   ├── service/
        │   └── util/
        └── resources/top/lmix/arquivosssh/
            ├── *.fxml
            └── *.css
```

### 📦 Pacotes principais

- `controller` -> controla as telas JavaFX
- `model` -> modelos de dados
- `service` -> SSH, SFTP, SQLite e terminal
- `util` -> utilitários, diálogos e helpers

---

## 🛠️ Tecnologias Utilizadas

- ☕ **Java 21**
- 🎨 **JavaFX 21**
- 📦 **Maven**
- 🔐 **JSch**
- 🗄️ **SQLite JDBC**
- ✍️ **RichTextFX**
- 💻 **JediTermFX**

---

## ✅ Pré-requisitos

Antes de compilar, tenha instalado:

- **JDK 21**
- **Maven 3.9+**

Verifique no terminal:

```bash
java -version
mvn -v
```

---

## 🐧 Compilando com Maven no Linux

## 1. Entrar na pasta do projeto

```bash
cd /caminho/para/ArquivosSSH
```

## 2. Compilar o projeto

```bash
mvn clean package
```

### 📦 Resultado

O artefato será gerado em:

```bash
target/ArquivosSSH-1.0-SNAPSHOT.jar
```

## 3. Executar em modo desenvolvimento

```bash
mvn javafx:run
```

## 4. Gerar imagem de runtime com JavaFX

```bash
mvn clean javafx:jlink
```

Isso gera uma imagem otimizada da aplicação dentro de:

```bash
target/arquivosssh/
```

---

## 🪟 Compilando com Maven no Windows

## 1. Abrir o terminal

Você pode usar:

- `PowerShell`
- `Prompt de Comando (cmd)`

## 2. Entrar na pasta do projeto

### PowerShell

```powershell
cd C:\caminho\para\ArquivosSSH
```

### CMD

```cmd
cd C:\caminho\para\ArquivosSSH
```

## 3. Compilar o projeto

### PowerShell / CMD

```powershell
mvn clean package
```

### 📦 Resultado

O JAR será gerado em:

```powershell
target\ArquivosSSH-1.0-SNAPSHOT.jar
```

## 4. Executar em modo desenvolvimento

```powershell
mvn javafx:run
```

## 5. Gerar imagem de runtime com JavaFX

```powershell
mvn clean javafx:jlink
```

Saída esperada:

```powershell
target\arquivosssh\
```

---

## ▶️ Fluxo de Uso Rápido

### 🔌 Conectar

1. Abra o programa
2. Clique em `+`
3. Preencha host, porta, usuário e autenticação
4. Salve a conexão
5. Clique com o botão direito sobre ela
6. Escolha `Conectar`

### 📤 Enviar arquivo

1. Selecione um arquivo no painel local
2. Arraste para o painel remoto

### 📥 Baixar arquivo

1. Selecione um arquivo no painel remoto
2. Arraste para o painel local

### 📝 Editar arquivo remoto

1. Dê duplo clique no arquivo remoto
2. Edite no editor interno
3. Salve
4. O upload será feito automaticamente

### ⚡ Executar snippet

1. Vá para a aba `Terminal`
2. Selecione um favorito
3. Clique em `Executar selecionado`

---

## 💾 Banco de Dados Local

O programa usa **SQLite** para persistência local.

Em ambientes Linux, o banco fica em algo como:

```text
~/.arquivosssh/arquivosssh.db
```

No Windows, o equivalente será criado dentro da pasta do usuário.

### O que é salvo no banco?

- 🔐 conexões SSH
- 📂 últimos diretórios acessados
- ⚡ snippets favoritos
- ⏱️ intervalo de atualização das métricas

---

## ℹ️ Sobre

### Aplicação

- **Nome:** ArquivosSSH
- **Versão:** 1.0-SNAPSHOT
- **Autor:** Leonam

---

## 🧪 Comandos Maven Mais Úteis

### Linux

```bash
mvn clean
mvn compile
mvn test
mvn package
mvn javafx:run
mvn javafx:jlink
```

### Windows

```powershell
mvn clean
mvn compile
mvn test
mvn package
mvn javafx:run
mvn javafx:jlink
```

---

## 📣 Observações

- ⚠️ Para abrir a interface gráfica, o ambiente precisa ter suporte a display gráfico.
- 🔐 O acesso SSH depende de um servidor remoto válido.
- 🧰 Recursos como `btop`, `htop` e outros dependem de estarem instalados no servidor.

---

## 🎯 Resumo

O **ArquivosSSH** junta em uma única interface:

- gerenciamento de conexões
- SFTP com drag and drop
- terminal SSH interativo
- edição remota
- monitoramento básico do servidor
- snippets persistentes

Tudo isso com **JavaFX + Maven + SQLite + JSch**. ✨
