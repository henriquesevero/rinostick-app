# RinoStick — mapa do repositório

O repositório tem **duas cópias completas e independentes** do app. Idioma do usuário: português do Brasil.

| Pasta | Para | Guia técnico |
|---|---|---|
| `versao-fire-stick-amazon/` | Fire TV Stick (versão principal, em uso e testada) | `versao-fire-stick-amazon/CLAUDE.md` |
| `versao-google-tv/` | Google TV / Android TV (testada no emulador de Google TV 14, não numa TV física) | `versao-google-tv/CLAUDE.md` (seção 0 = diferenças) |

Regras:
- Antes de mexer, leia o `CLAUDE.md` da pasta da versão em questão.
- Mudanças comuns (grade, visual, cartão de música, clima, ajustes) devem ser feitas **nas duas pastas**, a menos que o usuário peça só uma.
- Os dois APKs usam o mesmo ID (`com.rinostick.app`) e a mesma chave (`~/.android/firelauncher.keystore`, nunca versionar).
- Release no GitHub: anexar `RinoStick.apk`, `RinoStick-FireTV-kit.zip`, `RinoStick-GoogleTV.apk` e `RinoStick-GoogleTV-kit.zip` (gerados pelo `build.sh` de cada pasta) na mesma release, com esses nomes exatos, porque os links `releases/latest/download/<nome>` dos guias e dos instaladores dependem deles.
- **Fire TV não se configura sozinho** (Fire OS 8.1.x bloqueia ADB vindo do próprio aparelho): instalação por Mac ou Windows com o kit. No Google TV o assistente da TV funciona.
- Os instaladores `.bat` (Windows) são só ASCII e com quebra de linha CRLF; nunca foram testados num Windows de verdade.
- **Repositório privado, app de uso pessoal (desde a v1.11).** Os links `releases/latest/download/...` só abrem com login no GitHub, então os instaladores usam o APK que já vem no kit. Não tornar público sem antes tirar `assets/photos/time-*.jpg` (também do histórico e das releases). A atualização pelo próprio app não funciona com o repositório privado: atualizar pelo kit.
