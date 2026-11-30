# Personagens OMZ (Urban Fighter, Christal, Roxy, Lily) para Forge 1.20.1

Entidades hostis que usam os modelos Meshy/Mixamo do `OMZ.zip` (`urban_fighter`) do `Christal.zip` (`christal`), do `Roxy.zip` (`roxy`) e do `Lily.zip` (`lily`), com rig e animações
**Idle, Walk, Run e Attack** (soco em combo).

## Por que não é um .fbx / GeckoLib?
O Forge não lê FBX, e o GeckoLib só anima cubos rígidos. Este modelo é uma malha suave
(14.531 vértices, 10.395 triângulos, 23 ossos, pesos de skinning). Então o `tools/convert.py`
transforma o FBX em um arquivo compacto (`.omzmodel`, ~1,1 MB) e o mod faz o skinning na CPU.

## Compilar no GitHub (build.yml)
O projeto já vem completo (`build.gradle`, `gradle.properties`, `settings.gradle`, `mods.toml`) com o workflow
`.github/workflows/build.yml`. Suba tudo para um repositório no GitHub: a cada push ele compila com JDK 17 +
Gradle 8.1.1 e publica o `.jar` em *Actions > Build > Artifacts > omz-mod*.
Ajuste `mod_id`, `mod_group_id`, `mod_authors` etc. em `gradle.properties`.
O workflow nunca foi executado (sem acesso à rede aqui); se falhar, mande o log.

## Instalação em um mod já existente
1. Copie `src/main/java/com/example/omz/**` e `src/main/resources/assets/omz/**` para o seu mod.
2. **Troque o pacote** `com.example.omz` pelo pacote do seu mod, e o `MODID` `"omz"` pelo seu
   (inclua a pasta `assets/omz` -> `assets/<seu_modid>`).
3. Se o seu mod já tem classe principal, **não copie** `OmzMod.java`. Só adicione no construtor:
   `ModEntities.ENTITIES.register(modEventBus);` e aponte `OmzMod.MODID` / `OmzMod.LOGGER` do renderer
   para os seus.
4. Pegue os ovos de spawn na aba *Ovos de spawn* do criativo, ou use `/summon <modid>:urban_fighter`, `:christal`, `:roxy` ou `:lily` (ex.: `/summon omz:roxy`).

## Adicionar mais um personagem
1. `python3 tools/convert.py novo.fbx saida/ --tex novo.png` e copie para `assets/<modid>/models/entity/<nome>.omzmodel` e `textures/entity/<nome>.png`.
2. Crie `<Nome>Entity extends OmzFighterEntity` (só o construtor).
3. Registre em `ModEntities` (tipo + atributos) e em `ClientModEvents` (renderer com textura e modelo). Use `ChristalEntity` como molde.
4. Adicione a linha no `lang`.

## Ovos de spawn
Um por personagem (`ModItems`), com cores tiradas das texturas: Urban Fighter azul/branco, Christal azul-aço/marrom, Roxy vermelho/pele, Lily rosa/rosa claro.
Se o seu mod já tem classe principal, registre também `ModItems.ITEMS.register(modEventBus);`.

## Animações (nomes vêm do FBX)
| Uso      | Clip no arquivo   | Duração |
|----------|-------------------|---------|
| Idle     | `Idle_3`          | 10 s (loop) |
| Walk     | `Walking`         | 1,03 s (loop) |
| Run      | `Running`         | 0,63 s (loop), usado quando está perseguindo |
| Attack   | `Punch_Combo_1`   | 2,2 s, 4 socos |

O dano é aplicado nos ticks 12 e 27 do ataque, quando os punhos acertam (`HIT_TICKS` em
`UrbanFighterEntity`). A velocidade de walk/run acompanha a velocidade real da entidade.

## Ajustes comuns
- Tamanho: `SCALE` (hoje 1.5) em `OmzFighterEntity`. Ele controla o modelo, a hitbox (0,9 x 2,55), o alcance dos socos e a velocidade das animações.
- Dano, vida e velocidade: `createAttributes()` na entidade.
- Textura: reduzida de 4096² para 1024² (`--tex-size` no conversor). Os mapas normal/metallic/roughness
  não são usados pelo Minecraft vanilla.

## Reconverter / trocar o modelo
```
python3 tools/convert.py caminho/animado.fbx saida/ --tex caminho/textura.png --tex-size 1024
python3 tools/preview.py saida/urban_character.omzmodel poses.png   # confere as poses (precisa de matplotlib)
```
Requer Python 3 + numpy + Pillow. O FBX precisa ser binário, com skin e as animações
(o `*_All_animation.fbx` do zip).

## Status dos testes
- Conversor: validado (pose de repouso bate com o FBX; poses de idle/walk/run/punch conferidas em `docs/preview_poses.png`).
- `anim/OmzModel` e `anim/OmzAnimator` (Java puro): compilados e comparados com a referência em Python; skinning leva ~0,3 ms por frame.
- Entidade, renderer e registro: escritos para Forge 47.x / mappings oficiais, mas **não foram compilados nem
  rodados dentro do Minecraft** (sem Gradle/Forge neste ambiente). Se algo não compilar, mande o erro.

## Desempenho
Cada entidade desenha ~10 mil triângulos por frame. Está bom para algumas dezenas por vez; para hordas,
reduza a malha (decimate no Blender) e reconverta.
