package dev.nstut.questweft;

import dev.nstut.questweft.api.Objective;
import org.junit.Test;
import static org.junit.Assert.*;

public class EditorProviderTest {
    @Test public void customPredicateIsOptInAndSpecificToOneProvider() {
        String id = "tutorial:oven";
        Objective.register(id, Objective.Picker.TEXT, "ovens", tile -> Objective.Problem.WAITING);
        assertEquals("", Objective.get(id).textProblem("any"));
        Objective.textFilter(id, "iron"::equals, "Choose iron");
        assertEquals("Choose iron", Objective.get(id).textProblem("any"));
        assertEquals("", Objective.get(id).textProblem("iron"));
        assertEquals("", Objective.get("other:provider").textProblem("any"));
        try {
            Objective.textFilter(id, name -> true, "Override");
            fail("duplicate registration");
        } catch (IllegalStateException expected) {
            assertEquals("Choose iron", Objective.get(id).textProblem("stone"));
        }
    }
}
