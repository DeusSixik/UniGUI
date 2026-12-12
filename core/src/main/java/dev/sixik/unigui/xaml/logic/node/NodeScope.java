package dev.sixik.unigui.xaml.logic.node;

import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.logic.FunctionDefinition;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphProgram;

import java.util.Map;
import java.util.Optional;

/**
 * Документ, в котором описывается нода: доступен в {@link BaseNode#ports(NodePorts)} через {@link BaseNode#scope()}.
 * По нему нода находит параметр, переменную, событие или функцию, на которые ссылаются её атрибуты, и узнаёт типы
 * подключённых проводов.
 */
public interface NodeScope {
    /**
     * @return идентификатор ноды в графе
     */
    String nodeId();

    /**
     * @return тип ноды в документе, например {@code Raise.Buy}
     */
    String type();

    /**
     * @return у семейства ({@code Raise.*}) — часть типа после точки ({@code Buy}); иначе пустая строка
     */
    String suffix();

    /**
     * @return атрибуты ноды в документе
     */
    Map<String, String> attributes();

    /**
     * @return контракт документа: параметры, переменные, события, функции, анимации, виджеты
     */
    Contract contract();

    /**
     * @return функция, в графе которой стоит нода; {@code null} в графе событий
     */
    FunctionDefinition function();

    /**
     * @return {@code true}, если граф компилируется для запуска; {@code false} в редакторе, где атрибут, который ещё
     * не выбрали, не ошибка
     */
    boolean complete();

    /**
     * @param pin имя входа
     * @return тип выхода, подключённого к нему; {@code any}, если провода нет
     */
    String wired(String pin);

    /**
     * @return пользовательские события графа по именам
     */
    Map<String, GraphProgram.CustomEvent> customEvents();

    /**
     * @param id идентификатор другой ноды графа
     * @return она; пусто, если такой нет
     */
    Optional<GraphDefinition.Node> node(String id);

    /**
     * Ошибка с готовым текстом: компилятор покажет его как есть, с позицией ноды.
     *
     * @param message сообщение целиком, например {@code Node 'a' refers to ...}
     * @return исключение, которое нужно бросить
     */
    default NodeDescriptionException fail(String message) {
        return new NodeDescriptionException(message);
    }

    /**
     * @param attribute имя атрибута
     * @return его значение
     * @throws NodeDescriptionException если атрибута нет или он пуст
     */
    default String required(String attribute) {
        String value = attributes().get(attribute);
        if (value == null || value.isEmpty()) {
            throw fail("Node '" + nodeId() + "' (" + type() + ") requires " + attribute + ".");
        }
        return value;
    }

    /**
     * Атрибут, который автор выбирает после того, как поставил ноду: в редакторе он может быть пуст.
     *
     * @param attribute имя атрибута
     * @return значение; пустая строка, если его ещё не выбрали
     */
    default String chosen(String attribute) {
        return complete() ? required(attribute) : attributes().getOrDefault(attribute, "");
    }
}
