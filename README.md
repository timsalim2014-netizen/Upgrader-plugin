# Upgrader (Paper plugin)

Сборка: `mvn package` -> `target/UpgraderPlugin-1.0.0.jar` -> в папку `plugins/` (Paper 1.21.x, Java 21).

## Настройка цен
- Обычные предметы: `/upgrader setprice <МАТЕРИАЛ> <цена>` или `prices.yml` -> `prices:`.
- Кастомные предметы (Шар Огня, Крылья Ангела и т.д.): возьми настоящий предмет в руку и выполни
  `/upgrader register` (цена возьмётся из `named-prices`) или `/upgrader register <цена>`.
  Предмет сохраняется целиком в `items.yml`, совпадение проверяется точно (переименование не поможет).

## Команды
`/upgrader` — открыть GUI (предмет берётся из основной руки), `/upgrader price` — цена предмета в руке,
`/upgrader reload`, `setprice`, `removeprice`, `register`, `unregister <id>`, `items`.

Права: `upgrader.use` (по умолчанию все), `upgrader.admin` (op).
