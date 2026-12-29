package com.tksport.app;

import com.tksport.app.domain.model.ApiModels.Card;
import com.tksport.app.domain.model.ApiModels.SessionDetail;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class RegistrationTest {
    @Test public void registrationClampsToAvailablePlacesAndRejectsClosedSessions(){
        Card open=new Card(1,"","","Open",65000,2,"badminton",false);
        Card closed=new Card(2,"","","Cancelled",65000,5,"badminton",false);
        assertEquals(2,new SessionDetail(open,"","","",8,4).maxTickets());
        assertEquals(0,new SessionDetail(closed,"","","",8,3).maxTickets());
    }
}
