package com.dunerealms.jarvis;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RaidProtectionPolicyTest {
 @Test void ordinaryWildernessIsMineableButClaimsAndBuildDenialAreNot(){assertTrue(RaidProtectionPolicy.mining(0,true));assertFalse(RaidProtectionPolicy.mining(1,true));assertFalse(RaidProtectionPolicy.mining(0,false));}
 @Test void paidPartyMayEnterTargetEstateButNotAnotherProtectedRegion(){
  String target=UUID.randomUUID().toString(),own=NativeWorldGuard.prefix("clan",target)+"_c_0_0";
  assertTrue(RaidProtectionPolicy.spawn(List.of(own),target,true,false));assertTrue(RaidProtectionPolicy.spawn(List.of(),target,true,false));
  assertFalse(RaidProtectionPolicy.spawn(List.of(own,"dr_protected_capital"),target,true,false));
  assertFalse(RaidProtectionPolicy.spawn(List.of(NativeWorldGuard.prefix("clan",UUID.randomUUID().toString())+"_c_0_0"),target,true,false));
 }
 @Test void mobSpawnDenialAndPeacefulDifficultyFailBeforePayment(){String clan=UUID.randomUUID().toString();assertFalse(RaidProtectionPolicy.spawn(List.of(),clan,false,false));assertFalse(RaidProtectionPolicy.spawn(List.of(),clan,true,true));}
}
