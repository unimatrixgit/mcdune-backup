package com.dunerealms.jarvis;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IncineratorEmcTest {
    @Test
    void valuesAlternativesAndDeductsReturnedContainers() {
        var mixture = new IncineratorEmc.Ingredient(List.of(
            new IncineratorEmc.Option("milk_bucket","bucket"),
            new IncineratorEmc.Option("cream",null)
        ),2);
        var recipe = new IncineratorEmc.Conversion(List.of(mixture),Map.of("cheese",1));
        var result = IncineratorEmc.calculate(Map.of("milk_bucket",100,"bucket",70,"cream",50),List.of(recipe));
        assertEquals(60,result.get("cheese"));
    }

    @Test
    void dividesInputAcrossMainOutputAndByproduct() {
        var recipe = conversion("basalt",2,Map.of("asphalt",2,"tar",1));
        var result = IncineratorEmc.calculate(Map.of("basalt",12),List.of(recipe));
        assertEquals(8,result.get("asphalt"));
        assertEquals(8,result.get("tar"));
    }

    @Test
    void cyclesAndRecipesWithCheapAlternativesDoNotInheritExpensiveValues() {
        var recipe = new IncineratorEmc.Conversion(List.of(
            new IncineratorEmc.Ingredient(List.of(
                new IncineratorEmc.Option("diamond",null),new IncineratorEmc.Option("custom_b",null)
            ),1)),Map.of("gem",1));
        var result = IncineratorEmc.calculate(Map.of("diamond",8192),List.of(
            conversion("custom_a",1,Map.of("custom_b",1)),
            conversion("custom_b",1,Map.of("custom_a",1)),recipe));
        assertEquals(1,result.get("custom_a"));
        assertEquals(1,result.get("gem"));
        assertEquals(8192,result.get("diamond"));
    }

    @Test
    void customItemCanHaveItsOwnValueInsteadOfItsCarrierValue() {
        var result = IncineratorEmc.calculate(Map.of("minecraft:blaze_rod",128,"minecraft:coal",128),List.of(
            conversion("minecraft:coal",3,Map.of("dunerealms:fuel_rod",1))));
        assertEquals(384,result.get("dunerealms:fuel_rod"));
        assertEquals(128,result.get("minecraft:blaze_rod"));
    }

    private static IncineratorEmc.Conversion conversion(String input,int count, Map<String,Integer> outputs) {
        return new IncineratorEmc.Conversion(List.of(new IncineratorEmc.Ingredient(
            List.of(new IncineratorEmc.Option(input,null)),count)),outputs);
    }
}
