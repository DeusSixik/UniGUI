package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Копирование и дублирование файлов и папок проекта одной правкой. */
final class ProjectCopyTest {
    private static Project project() {
        Project project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        project.createScreen("main");
        return project;
    }

    @Test
    void aDuplicatedWidgetGetsAFreshFileAndTag() {
        Project project = project();
        project.createComponent("Card");
        Project.Copied copied = project.copy(List.of("components/card.xaml"), "components/");
        assertTrue(copied.ok(), copied.reason());
        assertEquals(List.of("components/cardCopy.xaml"), copied.created());
        assertTrue(project.text("components/cardCopy.xaml").orElseThrow().contains("x:Name=\"CardCopy\""));
        assertTrue(project.text("components/card.xaml").orElseThrow().contains("x:Name=\"Card\""), "the original stays");

        assertEquals(List.of("components/cardCopy2.xaml"), project.copy(List.of("components/card.xaml"), "components/").created());
        assertEquals("[]", project.check().toString(), "the copies do not clash with the original");

        assertTrue(project.undo());
        assertFalse(project.has("components/cardCopy2.xaml"), "one copy is one step of undo");
    }

    @Test
    void screensAndShadersKeepTheirNameInAnotherFolderAndGetACopyNameInTheirOwn() {
        Project project = project();
        String menus = project.createFolder("screens/", "menus");
        assertEquals(List.of("screens/menus/main.xaml"), project.copy(List.of("screens/main.xaml"), menus).created());
        assertEquals(List.of("screens/mainCopy.xaml"), project.copy(List.of("screens/main.xaml"), "screens/").created());

        project.createShaderGraphIn("shaders/", "glow", dev.sixik.unigui.xaml.shader.ShaderTargets.find("ui.background").orElseThrow());
        List<String> shader = project.copy(List.of("shaders/glow.shadergraph"), "shaders/").created();
        assertEquals(List.of("shaders/glowCopy.shadergraph"), shader);
        assertTrue(project.text(shader.get(0)).orElseThrow().contains("x:Name=\"glowCopy\""));
    }

    @Test
    void aFolderIsCopiedWithEverythingInIt() {
        Project project = project();
        String cards = project.createFolder("components/", "cards");
        project.createFolder(cards, "rare");
        project.createComponentIn(cards, "Card");
        project.createComponentIn(cards + "rare/", "Gem");
        Project.Copied copied = project.copy(List.of(cards), "components/");
        assertEquals(List.of("components/cardsCopy/"), copied.created());
        assertTrue(project.hasFolder("components/cardsCopy/rare/"));
        assertTrue(project.has("components/cardsCopy/cardCopy.xaml"));
        assertTrue(project.has("components/cardsCopy/rare/gemCopy.xaml"));
        assertEquals("[]", project.check().toString());
    }

    @Test
    void copiesStayInsideTheirKind() {
        Project project = project();
        project.createComponent("Card");
        assertFalse(project.copy(List.of("components/card.xaml"), "screens/").ok());
        assertFalse(project.copy(List.of("components/"), "components/").ok(), "a kind folder is not copied");
        String cards = project.createFolder("components/", "cards");
        assertFalse(project.copy(List.of(cards), cards).ok(), "a folder does not go into itself");
    }

    @Test
    void aCopyOfACopyCountsFromTheOriginalName() {
        Project project = project();
        project.createComponent("Card");
        project.copy(List.of("components/card.xaml"), "components/");
        assertEquals(List.of("components/cardCopy2.xaml"), project.copy(List.of("components/cardCopy.xaml"), "components/").created());
    }

    @Test
    void severalItemsMoveAndDeleteInOneStep() {
        Project project = project();
        project.createComponent("Card");
        project.createComponent("Badge");
        String cards = project.createFolder("components/", "cards");
        String inner = project.createFolder("components/", "inner");
        project.createComponentIn(inner, "Gem");
        assertEquals("", project.move(List.of("components/card.xaml", inner, inner + "gem.xaml"), cards));
        assertTrue(project.has("components/cards/card.xaml"));
        assertTrue(project.has("components/cards/inner/gem.xaml"), "a file inside a moved folder goes with it");
        assertTrue(project.undo());
        assertTrue(project.has("components/card.xaml") && project.has("components/inner/gem.xaml"));

        assertTrue(project.deleteIfUnused(List.of("components/card.xaml", "components/badge.xaml", inner)).isEmpty());
        assertFalse(project.has("components/card.xaml") || project.has("components/badge.xaml") || project.hasFolder(inner));
        assertTrue(project.undo());
        assertTrue(project.has("components/card.xaml") && project.hasFolder(inner));
    }
}
