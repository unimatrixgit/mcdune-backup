package com.dunerealms.gui;
import com.google.gson.JsonParser;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class CompanyHomeTest {
 @Test void commandDoesNotOpenTheOrdinaryPanel(){
  assertNull(SuppliedMenus.route("company",new String[]{"HOME"}));
  assertEquals("company",SuppliedMenus.route("company",new String[0]));
 }
 @Test void skipCompaniesWithoutHomes(){
  var data=JsonParser.parseString("{\"companies\":[{}, {\"homeBlock\":null}, {\"id\":1,\"homeBlock\":{}}, {\"id\":2,\"homeBlock\":{}}]}").getAsJsonObject();
  var homes=OrganisationMenus.companyHomes(data);
  assertEquals(2,homes.size());
  assertEquals(2,homes.get(1).get("id").getAsInt());
 }
}
