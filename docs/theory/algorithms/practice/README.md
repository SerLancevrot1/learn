# Практика: разбери чужой алгоритм в Learn

[Алгоритмы](../README.md) · [Основные приёмы](../foundations/README.md) · [Выбор структуры под запросы](../advanced/state-and-queries.md)

Ты ревьюишь изменения перед релизом. Примеры из `main` выглядят убедительно, но интеграция требует других контрактов. ***Сначала зафиксируй контракт и воспроизведи сбой, потом правь реализацию.*** Ниже задания специально читают текущие решения, а не их исправленные копии.

## Три ревью на 35 минут

В трёх ревью тебе предстоит проверить решение, предложить вход с ошибкой и объяснить изменение. Тайминг помогает оставить время для доказательства результата.

| Ситуация | Что доказать | Проверка, которую нельзя пропустить |
| --- | --- | --- |
| **Окно:** ищем самый длинный участок телеметрии без повторных ASCII-кодов. [Текущий код](../../../../src/main/java/ru/learn/leet/code/easy/LongestSubstringWithoutRepeatingCharacters.java). | После `right` окно `[left,right]` уникально, `left` не уменьшается; ответ учитывает и строки без повторов. | `abc → 3`, `abba → 2`, пустая строка → 0. Возвращать длину в UTF-16, Unicode code points или пользовательских символах? Это разные контракты. |
| **Граница:** повторная доставка начинается с первого offset не меньше `target`. [Текущий код](../../../../src/main/java/ru/learn/leet/code/easy/SearchInsertPosition.java). | В `[0, lo)` значения меньше цели, в `[hi, n)` не меньше; аргументы рекурсии нельзя переставлять. Сравни рекурсивный и итеративный варианты. | Промежуток, первая из равных, `target` за последним элементом. Если offsets могут быть больше `int`, меняется тип данных, а не приём. |
| **Слияние:** записываем результат в буфер, переданный вызывающим кодом. [Текущий код](../../../../src/main/java/ru/learn/leet/code/easy/MergeSortedArray.java). | После каждого шага заполненный суффикс уже окончателен; запись справа не трогает непрочитанный префикс. Присваивание параметру не меняет объект вызывающего кода. | Пустой левый буфер логически (`m=0`), но с физически выделенным местом. Проверяй содержимое массива вызывающего, а не строку в stdout. |

**Дополнительное ревью.** [Two Sum](../../../../src/main/java/ru/learn/leet/code/easy/TwoSums.java) ищет пару через `target - value`. Если вход допускает весь диапазон `int`, приводи к `long` **до** вычитания или явно отклоняй дополнение вне диапазона. Для дерева проверь отдельно [высоту в узлах](../../../../src/main/java/ru/learn/leet/code/easy/MaximumDepthBinaryTree.java) и [порядок посещения](../../../../src/main/java/ru/learn/leet/code/easy/BinaryTreeInorderTraversal.java). Затем добавь случай с глубокой цепочкой: при непредсказуемой глубине важна не только асимптотика, но и ограничение стека.

## Трассировка дерева 15 минут

Возьми дерево из [разбора](../foundations/README.md#10-деревья). Не пиши код с нуля. Сначала определи контракт: `height(node)` возвращает число узлов в самом длинном пути от `node` до листа. Пустое поддерево — 0. Прежде чем раскрыть ответ, заполни три столбца:

| Вызов | Уже знает этот вызов | Что должно вернуться |
| --- | --- | --- |
| `height(null)` | Детей нет | … |
| `height(1)` | Оба ребёнка пусты | … |
| `height(3)` | Левый ребёнок вернул 1, правый — 1 | … |
| `height(10)` | Левый ребёнок пуст, правый вернул 1 | … |
| `height(8)` | Два поддерева уже посчитаны | … |

<details>
<summary>Ответ: локальная формула, одна строка трассы на возвращение</summary>

```java
static int height(TreeNode node) {
    if (node == null) return 0;
    int left = height(node.left);
    int right = height(node.right);
    return 1 + Math.max(left, right);
}
```

Ответы: 0, 1, 2, 2, 3. У каждого вызова **свои** `left` и `right`; значения не перепрыгивают между поддеревьями. Если отвлёкся, отметь, какой потомок уже вернул результат.

</details>

**Сделай два изменения входа.** Удали правого ребёнка у 10: станет ли минимальная глубина равна максимальной? (У 10 появился лист на глубине 2, максимум остаётся 3.) Затем переставь 6 на 9 и оставь его справа от 3. Для BST нарисуй не таблицу возвратов, а `node | lower | upper`: 9 нарушает верхнюю границу 8, заданную корнем. **Не используй одну универсальную трассу для всех задач:** высота собирает результат снизу, BST передаёт ограничение сверху, BFS двигает границу уровня.

## Как запустить тесты деревьев

Используй тесты, чтобы проверить разбор дерева после ручной трассировки. Сравни прогноз с результатом на тех же входных данных.

Из корня Learn с JDK 17+:

```powershell
.\mvnw.cmd -Dtest=AlgorithmInterviewLabTest test
```

Этот [JUnit-набор](../../../../src/test/java/ru/learn/interview/AlgorithmInterviewLabTest.java) не требует Docker или внешних сервисов. На первом запуске Maven может скачать зависимости; если они уже есть локально, добавь `-o`. Ожидаются 5 успешных тестов. Сравнение двух реализаций покрывает все 65 форм дерева до пяти узлов, сверяя высоту существующего рекурсивного решения с BFS. Вырожденная цепочка из 25 000 узлов проверяет только итеративную модель: размер стека и порог падения рекурсии зависят от окружения.

*Следующее упражнение:* в отдельной копии реализуй [пустой итеративный preorder](../../../../src/main/java/ru/learn/leet/code/easy/BinaryTreePreorderTraversalIteratively.java), затем добавь сравнение с готовым рекурсивным preorder на малых деревьях. У стека LIFO сначала положи правого ребёнка, затем левого. Проверь одинаковые значения разных узлов: равенство значений не означает, что один узел надо пропустить.

## Воспроизводимая проверка на Java 17

Эта проверка воспроизводит один случай в отдельном временном классе. Она подходит, когда нужно быстро подтвердить вывод на Java 17.

Из корня Learn запусти команды ниже. Нужен **JDK 17+** (`java` и `javac` в `PATH`). Maven, сеть и базы не нужны. Исходники остаются на месте, временный класс и результаты компиляции появятся в отдельной временной папке.

```powershell
$scratch = Join-Path ([System.IO.Path]::GetTempPath()) ('learn-algo-' + [guid]::NewGuid())
New-Item -ItemType Directory -Path $scratch | Out-Null
$probe = Join-Path $scratch 'AlgoReview.java'
$md = Get-Content -LiteralPath 'docs/theory/algorithms/practice/README.md' -Raw -Encoding UTF8
$fixture = $md.Substring($md.IndexOf('<summary>Исходник проверок:'))
$javaBlock = [regex]::Match($fixture, '(?s)```java\r?\n(.*?)\r?\n```').Groups[1].Value
if (!$javaBlock) { throw 'Java block not found' }
[System.IO.File]::WriteAllText($probe, $javaBlock, [Text.UTF8Encoding]::new($false))
$src = 'src/main/java/ru/learn/leet/code'
$sources = @(
  "$src/util/TreeNode.java", "$src/easy/MaximumDepthBinaryTree.java",
  "$src/easy/BinaryTreeInorderTraversal.java", "$src/easy/SearchInsertPosition.java",
  "$src/easy/LongestSubstringWithoutRepeatingCharacters.java",
  "$src/easy/MergeSortedArray.java", "$src/easy/TwoSums.java", $probe
)
javac --release 17 -encoding UTF-8 -d $scratch @sources
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed' }
java -cp $scratch AlgoReview
```

Красный результат в исходной версии означает **воспроизведённую** проблему. После своего исправления повтори те же команды и добавь к запуску `--strict`: красная проверка вернёт ненулевой код. Повтори также тест на обычном входе, чтобы исправление краёв не сломало рабочий случай.

<details>
<summary>Исходник проверок: точечные случаи и медленный эталон окна</summary>

```java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import ru.learn.leet.code.easy.*;
import ru.learn.leet.code.util.TreeNode;

public class AlgoReview {
    private static int failures;

    private static void check(String name, Object expected, Object actual) {
        boolean ok = Objects.deepEquals(expected, actual);
        if (!ok) failures++;
        System.out.printf("%s %-24s expected=%s actual=%s%n",
                ok ? "OK " : "RED", name, show(expected), show(actual));
    }

    private static Object show(Object value) {
        return value instanceof int[] a ? Arrays.toString(a) : value;
    }

    public static void main(String[] args) {
        check("window: empty", 0,
                LongestSubstringWithoutRepeatingCharacters.lengthOfLongestSubstring(""));
        check("window: no repeats", 3,
                LongestSubstringWithoutRepeatingCharacters.lengthOfLongestSubstring("abc"));
        check("window: stale index", 2,
                LongestSubstringWithoutRepeatingCharacters.lengthOfLongestSubstring("abba"));

        check("lower bound: present", 2,
                SearchInsertPosition.searchInsert(new int[]{1, 3, 5, 6}, 5));
        check("lower bound: gap", 1,
                SearchInsertPosition.searchInsert(new int[]{1, 3, 5, 6}, 2));
        check("lower bound: first tie", 1,
                SearchInsertPosition.searchInsert(new int[]{1, 2, 2, 2, 4}, 2));

        int[] emptyLeft = {0};
        MergeSortedArray.merge(emptyLeft, 0, new int[]{1}, 1);
        check("merge: empty left", new int[]{1}, emptyLeft);
        int[] tied = {1, 3, 0, 0};
        MergeSortedArray.merge(tied, 2, new int[]{2, 3}, 2);
        check("merge: equal keys", new int[]{1, 2, 3, 3}, tied);

        check("two sum: overflow", null,
                TwoSums.twoSum(new int[]{Integer.MIN_VALUE, -1}, Integer.MAX_VALUE));

        TreeNode root = new TreeNode(8,
                new TreeNode(3, new TreeNode(1), new TreeNode(6)),
                new TreeNode(10, null, new TreeNode(14)));
        check("tree: empty", 0, MaximumDepthBinaryTree.maxDepth(null));
        check("tree: depth in nodes", 3, MaximumDepthBinaryTree.maxDepth(root));
        check("tree: inorder", List.of(1, 3, 6, 8, 10, 14),
                BinaryTreeInorderTraversal.inorderTraversal(root));

        // Эталон на коротком входе проверяет свойство, а не только примеры.
        int exhaustiveFailures = 0;
        for (int length = 0; length <= 6; length++) {
            for (int mask = 0; mask < (1 << length); mask++) {
                String s = binaryWord(length, mask);
                int expect = slowLongest(s);
                int actual = LongestSubstringWithoutRepeatingCharacters.lengthOfLongestSubstring(s);
                if (actual != expect) exhaustiveFailures++;
            }
        }
        check("window: 127 binary words", 0, exhaustiveFailures);
        System.out.println("Failed checks: " + failures);
        if (Arrays.asList(args).contains("--strict") && failures > 0) System.exit(1);
    }

    private static String binaryWord(int length, int mask) {
        var word = new StringBuilder(length);
        for (int j = 0; j < length; j++) word.append((mask & (1 << j)) == 0 ? 'a' : 'b');
        return word.toString();
    }

    private static int slowLongest(String s) {
        int best = 0;
        for (int l = 0; l < s.length(); l++) {
            var seen = new ArrayList<Character>();
            for (int r = l; r < s.length() && !seen.contains(s.charAt(r)); r++) {
                seen.add(s.charAt(r));
                best = Math.max(best, r - l + 1);
            }
        }
        return best;
    }
}
```

</details>

## Что объяснить на итоговом ревью

Собери итог по каждому сценарию из найденной проблемы, минимального воспроизведения и проверки исправленного инварианта.

1. Какой вход сломал **старый инвариант**, а какой подтвердил исправление?
2. Что делает реализацию читаемой: один диапазон `[lo, hi)`, явный суффикс результата или тип с именованными полями вместо массива служебных чисел?
3. Где расходуется память: карта уникальных кодов, стек вызовов, временный массив? Отдельно назови стоимость выдачи результатов.
4. Как проверить большой вход: отдели проверку корректности на малом эталоне от измерений на данных с реальным распределением. Одно удачное измерение не доказывает заявленную сложность.
