package com.tksport.app.domain;

import com.tksport.app.domain.model.DisplayTime;
import org.junit.Test;
import static org.junit.Assert.*;

public class DisplayTimeTest {
    @Test public void vietnameseDateAndShortTime() {
        assertEquals("01/02/2027",DisplayTime.date("2027-02-01"));
        assertEquals("18:00",DisplayTime.hour("18:00:00"));
    }
    @Test public void missingOrPartialTimesNeverCrash(){
        assertEquals("—",DisplayTime.hour(null));
        assertEquals("—",DisplayTime.date(""));
        assertEquals("9",DisplayTime.hour("9"));
    }
}