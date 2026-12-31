package com.techyuva.model;

/**
 * Represents the Emergency Contact configuration stored in Cloud Firestore at:
 * app_settings/emergency_contact
 */
public class EmergencyContact {

    public static final String COLLECTION_APP_SETTINGS = "app_settings";
    public static final String DOCUMENT_EMERGENCY_CONTACT = "emergency_contact";

    private String contactId;
    private String contactName;
    private String phoneNumber;
    private String serviceDescription;
    private boolean active;

    public EmergencyContact() {
    }

    public EmergencyContact(
            String contactId,
            String contactName,
            String phoneNumber,
            String serviceDescription,
            boolean active
    ) {
        this.contactId = contactId;
        this.contactName = contactName;
        this.phoneNumber = phoneNumber;
        this.serviceDescription = serviceDescription;
        this.active = active;
    }

    public String getContactId() {
        return contactId;
    }

    public void setContactId(String contactId) {
        this.contactId = contactId;
    }

    public String getContactName() {
        return contactName;
    }

    public void setContactName(String contactName) {
        this.contactName = contactName;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public String getServiceDescription() {
        return serviceDescription;
    }

    public void setServiceDescription(String serviceDescription) {
        this.serviceDescription = serviceDescription;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    @Override
    public String toString() {
        return "EmergencyContact{contactId='" + contactId
                + "', contactName='" + contactName
                + "', phoneNumber='" + phoneNumber
                + "', active=" + active + "}";
    }
}
