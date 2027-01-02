package com.dunerealms.desert;
import org.bukkit.configuration.file.YamlConfiguration;
import static com.dunerealms.desert.SpiceQuota.*;

class DesertTest {
    public static void main(String[] args) {
        assert Math.abs(Carryall.speed(.05)-.15)<1e-8;
        assert Deathstill.EACH==2;
        var votes=new YamlConfiguration();
        assert appointment(votes,1000)==null;
        votes.set("appointments.steward.week",0L);
        votes.set("appointments.steward.house","Atreides");
        votes.set("appointments.steward.emperor","A");
        votes.set("votes.emperor.0.tally.A",2);
        assert appointment(votes,1000).house().equals("Atreides");
        assert appointment(votes,WEEK)==null;
        votes.set("votes.emperor.0.tally.B",3);
        assert appointment(votes,1000)==null;
        assert !mayChallenge(999,1000,0,9,10,"collecting");
        assert mayChallenge(1000,1000,0,9,10,"collecting");
        assert !mayChallenge(1000,1000,0,10,10,"collecting");
        assert !mayChallenge(1000,1000,0,9,10,"defended");
        assert !mayChallenge(WEEK-1,1000,0,9,10,"collecting");
        assert capture(119,true,false)==120;
        assert capture(119,true,true)==0;
        assert capture(119,false,false)==0;
        System.out.println("Quota and conquest rules passed");
    }
}
