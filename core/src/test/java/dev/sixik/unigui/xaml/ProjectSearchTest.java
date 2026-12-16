package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.project.ProjectSearch;
import dev.sixik.unigui.xaml.project.ProjectSearch.Hit;
import dev.sixik.unigui.xaml.project.ProjectSearch.Kind;
import dev.sixik.unigui.xaml.project.ProjectSearch.Source;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Поиск по документам проекта. */
final class ProjectSearchTest {
    private static final String CARD = """
            <Component Name="ProductCard">
              <Component.Contract>
                <Param Name="Title" Type="string" Default="Apple"/>
                <Var Name="Amount" Type="int"/>
                <Event Name="Bought" Direction="Out" Args="amount:int"/>
              </Component.Contract>
              <Component.Graph>
                <Node Id="n1" Type="Event.Construct" X="20" Y="40"/>
                <Node Id="n2" Type="Var.Set" Name="Amount" value="7" X="20" Y="40"/>
                <Wire From="n1.then" To="n2.exec"/>
                <Comment Id="c1" Text="Starting amount" X="0" Y="0" Width="10" Height="10"/>
              </Component.Graph>
              <Component.Functions>
                <Function Name="Total" Outputs="sum:int">
                  <Var Name="partial" Type="int"/>
                  <Node Id="f1" Type="Var.Get" Name="Amount"/>
                </Function>
              </Component.Functions>
              <Component.Animations>
                <Animation Name="Appear" Duration="1">
                  <Track Target="buy" Property="opacity"><Key Time="0" Value="0"/></Track>
                  <Track Target="buy" Property="x"/>
                </Animation>
              </Component.Animations>
              <VBox>
                <!-- the buy row -->
                <Button id="buy" text="Buy now"/>
                <ScrollView><ScrollView.Content><Label>Only today</Label></ScrollView.Content></ScrollView>
              </VBox>
            </Component>
            """;

    private final ProjectSearch search = new ProjectSearch();

    private List<Hit> find(String query) {
        return search.search(List.of(new Source("components/card.xaml", CARD), new Source("textures/buy.png", null)),
                query).hits();
    }

    private List<String> brief(String query) {
        return find(query).stream().map(hit -> hit.kind() + " " + hit.title()
                + (hit.match().isEmpty() ? "" : " | " + hit.match())).toList();
    }

    @Test
    void onePlaceGivesOneHit() {
        assertEquals(List.of("ANIMATION Appear | Target=\"buy\"", "TEXT <!-- the buy row -->", "WIDGET Button #buy",
                "FILE buy.png"), brief("buy"));
    }

    @Test
    void variablesNodesAndCommentsAreFound() {
        assertEquals(List.of("VARIABLE Amount", "VARIABLE Bought | Args=\"amount:int\"", "NODE Set Amount",
                "COMMENT Starting amount", "NODE Get Amount"), brief("AMOUNT"));
        Hit inFunction = find("amount").get(4);
        assertEquals("Total", inFunction.graph());
        assertEquals("f1", inFunction.name());
        assertEquals("Total", find("partial").get(0).graph());
        assertEquals(List.of("FUNCTION Total"), brief("total"));
    }

    @Test
    void valuesAndTextBetweenTagsAreSearched() {
        assertEquals(List.of("VARIABLE Title | Default=\"Apple\""), brief("apple"));
        assertEquals(List.of("WIDGET Button #buy | text=\"Buy now\""), brief("text=\"buy"));
        assertEquals(List.of("WIDGET Label | Only today"), brief("only today"));
        assertEquals(List.of("NODE Set Amount | value=\"7\""), brief("7"));
    }

    @Test
    void nodePlacementIsNotText() {
        assertTrue(find("40").isEmpty());
        assertTrue(find("  ").isEmpty());
    }

    @Test
    void aWidgetIsFoundAgainByItsPath() {
        Hit label = find("only today").get(0);
        UiDocument document = dev.sixik.unigui.xaml.format.XamlFormat.INSTANCE.read(CARD);
        assertEquals("Label", label.widget().resolve(document).orElseThrow().type().local());
        assertEquals(CARD.lines().toList().get(label.line() - 1).indexOf("<Label") + 1, label.column());
    }

    @Test
    void aBrokenDocumentIsStillSearched() {
        var hits = search.search(List.of(new Source("a.xaml", "<VBox><Button id=\"buy\"><Label text=\"Buy\"")), "buy").hits();
        assertEquals(List.of("Button #buy", "Label"), hits.stream().map(Hit::title).toList());
    }

    @Test
    void longListsAreCut() {
        String many = "<VBox>" + "<Label text=\"x\"/>".repeat(ProjectSearch.LIMIT + 5) + "</VBox>";
        var result = search.search(List.of(new Source("a.xaml", many)), "label");
        assertTrue(result.truncated());
        assertEquals(ProjectSearch.LIMIT, result.hits().size());
    }
}
