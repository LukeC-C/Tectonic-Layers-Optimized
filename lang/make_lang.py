"""Writes lang/*.json. Edit the tables here, then run: python lang/make_lang.py"""
import json, os

KEYS = ["config.title", "config.header", "config.subheader", "config.order_hint", "config.anchor_hint",
        "config.spawn_and_height", "config.spawn", "config.pick_spawn", "config.overworld_floor",
        "config.overworld_ceiling", "config.slider", "config.auto_value", "config.reset", "config.active_layers",
        "config.layer_row", "config.anchor_tag", "config.move_up", "config.move_down", "config.remove",
        "config.boundary", "config.add_dimension_button", "config.add_dimension", "config.save", "config.cancel",
        "config.back", "config.no_more_dimensions", "mode.auto", "mode.islands", "mode.caves",
        "dimension.overworld", "dimension.nether", "dimension.end", "create_world.configure_stack"]

T = {
 "en_us": ["Tectonic Layers", "Tectonic Layers: World Stack",
   "Set up layers, spawn and boundaries before creating the world.",
   "Top-to-bottom order: this is how the dimensions are stacked in the world.",
   "The Overworld is the playable anchor; you can move the Nether/End, remove layers and choose boundaries.",
   "Spawn and height", "Starting spawn: %s", "Choose spawn", "Overworld floor", "Overworld ceiling", "%s: %s",
   "Auto (%s)", "R", "Active layers", "%s. %s", "[anchor]", "Up", "Down", "Remove",
   "Boundary %s -> %s: %s / %s", "+ Add dimension", "Add dimension", "Save", "Cancel", "Back",
   "No more dimensions are available in this preset.", "Auto", "Islands / void", "Caves / blend",
   "Overworld", "Nether", "End", "Configure dimension stack"],
 "fr_fr": ["Tectonic Layers", "Tectonic Layers : empilement du monde",
   "Configurez les couches, le point d'apparition et les frontières avant de créer le monde.",
   "Ordre de haut en bas : c'est ainsi que les dimensions sont empilées dans le monde.",
   "L'Overworld est l'ancre jouable ; vous pouvez déplacer le Nether et l'End, retirer des couches et choisir les frontières.",
   "Apparition et hauteur", "Apparition initiale : %s", "Choisir l'apparition", "Plancher de l'Overworld",
   "Plafond de l'Overworld", "%s : %s", "Auto (%s)", "R", "Couches actives", "%s. %s", "[ancre]", "Monter",
   "Descendre", "Retirer", "Frontière %s -> %s : %s / %s", "+ Ajouter une dimension", "Ajouter une dimension",
   "Enregistrer", "Annuler", "Retour", "Aucune autre dimension n'est disponible dans ce préréglage.",
   "Auto", "Îles / vide", "Grottes / mélange", "Overworld", "Nether", "End",
   "Configurer l'empilement des dimensions"],
 "zh_cn": ["Tectonic Layers", "Tectonic Layers：世界堆叠", "在创建世界之前，配置图层、出生点和边界。",
   "从上到下的顺序：维度在世界中就是按此顺序堆叠的。",
   "主世界是可游玩的锚点；你可以移动下界/末地、移除图层并选择边界。",
   "出生点与高度", "初始出生点：%s", "选择出生点", "主世界底部", "主世界顶部", "%s：%s", "自动（%s）", "R",
   "已启用的图层", "%s. %s", "[锚点]", "上移", "下移", "移除", "边界 %s -> %s：%s / %s", "+ 添加维度", "添加维度",
   "保存", "取消", "返回", "此预设中没有更多可用的维度。", "自动", "岛屿 / 虚空", "洞穴 / 混合",
   "主世界", "下界", "末地", "配置维度堆叠"],
 "ja_jp": ["Tectonic Layers", "Tectonic Layers：ワールドのスタック",
   "ワールドを作成する前に、レイヤー・スポーン地点・境界を設定します。",
   "上から下の順序：この順番でディメンションがワールドに積み重なります。",
   "オーバーワールドはプレイの基準となるレイヤーです。ネザー/エンドの移動、レイヤーの削除、境界の選択ができます。",
   "スポーンと高さ", "初期スポーン：%s", "スポーンを選択", "オーバーワールドの底", "オーバーワールドの天井",
   "%s：%s", "自動（%s）", "R", "有効なレイヤー", "%s. %s", "[基準]", "上へ", "下へ", "削除",
   "境界 %s -> %s：%s / %s", "+ ディメンションを追加", "ディメンションを追加", "保存", "キャンセル", "戻る",
   "このプリセットで追加できるディメンションはもうありません。", "自動", "浮島 / 奈落", "洞窟 / 混合",
   "オーバーワールド", "ネザー", "ジ・エンド", "ディメンションのスタックを設定"],
 "ko_kr": ["Tectonic Layers", "Tectonic Layers: 월드 스택", "월드를 만들기 전에 레이어, 스폰 지점, 경계를 설정하세요.",
   "위에서 아래 순서: 차원이 월드에 이 순서로 쌓입니다.",
   "오버월드는 플레이 기준이 되는 레이어입니다. 네더/엔드를 옮기고, 레이어를 제거하고, 경계를 선택할 수 있습니다.",
   "스폰 및 높이", "초기 스폰: %s", "스폰 선택", "오버월드 바닥", "오버월드 천장", "%s: %s", "자동 (%s)", "R",
   "활성 레이어", "%s. %s", "[기준]", "위로", "아래로", "제거", "경계 %s -> %s: %s / %s", "+ 차원 추가", "차원 추가",
   "저장", "취소", "뒤로", "이 프리셋에서 더 이상 추가할 수 있는 차원이 없습니다.", "자동", "섬 / 공허", "동굴 / 혼합",
   "오버월드", "네더", "엔드", "차원 스택 설정"],
 "ru_ru": ["Tectonic Layers", "Tectonic Layers: стек мира",
   "Настройте слои, точку появления и границы перед созданием мира.",
   "Порядок сверху вниз: именно так измерения складываются в мире.",
   "Верхний мир — основной игровой слой; можно перемещать Незер и Энд, удалять слои и выбирать границы.",
   "Появление и высота", "Начальная точка появления: %s", "Выбрать точку появления", "Дно Верхнего мира",
   "Потолок Верхнего мира", "%s: %s", "Авто (%s)", "R", "Активные слои", "%s. %s", "[основа]", "Выше", "Ниже",
   "Убрать", "Граница %s -> %s: %s / %s", "+ Добавить измерение", "Добавить измерение", "Сохранить", "Отмена",
   "Назад", "В этом пресете больше нет доступных измерений.", "Авто", "Острова / пустота", "Пещеры / смешение",
   "Верхний мир", "Незер", "Энд", "Настроить стек измерений"],
 "pt_br": ["Tectonic Layers", "Tectonic Layers: pilha do mundo",
   "Configure camadas, ponto de nascimento e fronteiras antes de criar o mundo.",
   "Ordem de cima para baixo: é assim que as dimensões são empilhadas no mundo.",
   "A Superfície é a âncora jogável; você pode mover o Nether/End, remover camadas e escolher fronteiras.",
   "Nascimento e altura", "Nascimento inicial: %s", "Escolher nascimento", "Piso da Superfície", "Teto da Superfície",
   "%s: %s", "Auto (%s)", "R", "Camadas ativas", "%s. %s", "[âncora]", "Subir", "Descer", "Remover",
   "Fronteira %s -> %s: %s / %s", "+ Adicionar dimensão", "Adicionar dimensão", "Salvar", "Cancelar", "Voltar",
   "Não há mais dimensões disponíveis nesta predefinição.", "Auto", "Ilhas / vazio", "Cavernas / mistura",
   "Superfície", "Nether", "End", "Configurar pilha de dimensões"],
 "es_es": ["Tectonic Layers", "Tectonic Layers: stack del mundo",
   "Configura capas, spawn y fronteras antes de crear el mundo.",
   "Orden de arriba hacia abajo: así se apilan las dimensiones en el mundo.",
   "El Overworld es el ancla jugable; puedes mover el Nether/End, quitar capas y elegir fronteras.",
   "Spawn y altura", "Spawn inicial: %s", "Elegir spawn", "Piso del Overworld", "Techo del Overworld", "%s: %s",
   "Auto (%s)", "R", "Capas activas", "%s. %s", "[ancla]", "Subir", "Bajar", "Quitar",
   "Frontera %s -> %s: %s / %s", "+ Agregar dimensión", "Agregar dimensión", "Guardar", "Cancelar", "Volver",
   "No hay más dimensiones disponibles en este preset.", "Auto", "Islas / vacío", "Cuevas / mezcla",
   "Overworld", "Nether", "End", "Configurar stack de dimensiones"],
}
# Portugal: same as Brazil apart from a few words.
T["pt_pt"] = [s.replace("você pode", "pode").replace("Salvar", "Guardar") for s in T["pt_br"]]
# Every Spanish locale Minecraft ships uses the Spanish table.
for loc in ["es_ar", "es_cl", "es_ec", "es_mx", "es_uy", "es_ve"]:
    T[loc] = T["es_es"]

out = os.path.dirname(os.path.abspath(__file__))
for loc, vals in T.items():
    assert len(vals) == len(KEYS), (loc, len(vals))
    for k, v in zip(KEYS, vals):
        assert v.count("%s") == T["en_us"][KEYS.index(k)].count("%s"), (loc, k)
    with open(os.path.join(out, loc + ".json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump({"tectoniclayers." + k: v for k, v in zip(KEYS, vals)}, f, ensure_ascii=False, indent=2)
        f.write("\n")
print("wrote", len(T), "languages")
