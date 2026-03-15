package foodsearch.entity;

import lombok.Data;

import java.io.Serializable;

@Data
public class Delivery {
    public Delivery() {
        //Default Constructor
    }

    private String id;
    private String orderId;
    private String foodName;
    private String storeName;
    private String stationName;
}
