package com.transit.arctransit.fleet.ui;

import com.transit.arctransit.common.ui.RefreshButton;
import com.transit.arctransit.common.ui.Dialogs;
import com.transit.arctransit.common.ui.FormInputs;

import com.transit.arctransit.fleet.CreateFleetUnitErrorCommand;
import com.transit.arctransit.fleet.ChangeVehicleAvailabilityCommand;
import com.transit.arctransit.fleet.VehicleAvailabilityHistoryView;
import com.vaadin.flow.component.textfield.TextArea;
import java.time.Instant;
import com.transit.arctransit.fleet.FleetManagementService;
import com.transit.arctransit.fleet.FleetUnitQuery;
import com.transit.arctransit.fleet.FleetUnitSummaryView;
import com.transit.arctransit.fleet.FleetUnitView;
import com.transit.arctransit.fleet.UpdateFleetUnitErrorCommand;
import com.transit.arctransit.fleet.UpdateFleetStateCommand;

import com.transit.arctransit.common.exception.BusinessConflictException;
import com.transit.arctransit.common.exception.CommandValidationException;
import com.transit.arctransit.common.exception.ResourceNotFoundException;
import com.transit.arctransit.common.ui.MainLayout;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.transit.arctransit.common.ui.ConfirmationDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.transit.arctransit.common.ui.DataGrids;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;

import jakarta.annotation.security.RolesAllowed;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

//  fleet Management dashboard
@Route(
        value = "fleet",
        layout = MainLayout.class
)

@PageTitle("Fleet Management")

@RolesAllowed({
        "SYSTEM_ADMIN",
        "OPERATIONS_STAFF"
})

public class FleetManagementView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(FleetManagementView.class);

    private static final String SYSTEM_ADMIN_ROLE = "SYSTEM_ADMIN";
    private static final String OPERATIONS_STAFF_ROLE = "OPERATIONS_STAFF";

    // dependencies
    private final FleetManagementService fleetService;
    private final transient AuthenticationContext authenticationContext;
    private final Grid<FleetUnitSummaryView> grid = DataGrids.create();
    private final Dialog detailsDialog = Dialogs.details("Bus Details");
    private String currentSearchFilter = "";

    // constructor
    public FleetManagementView(FleetManagementService fleetService, AuthenticationContext authenticationContext) {
	    this.fleetService = fleetService;
	    this.authenticationContext = authenticationContext;
    	
    configureView();
	configureGrid();

	HorizontalLayout header = createHeader();
	VerticalLayout gridContainer = new VerticalLayout(header, grid);
				   gridContainer.setSizeFull();
				   gridContainer.setPadding(false);
				   gridContainer.setSpacing(false);
				   	
	add(gridContainer);
    expand(gridContainer);
    }

    // fleet dashboard view
    private void configureView() {
	setSizeFull();
	setPadding(false);
	setSpacing(false);
    }

    // header
    private HorizontalLayout createHeader() {
    		HorizontalLayout header = new HorizontalLayout();
    						 header.setWidthFull();
    						 header.setPadding(true);
    						 header.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
    						 header.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);

    // page title
	H2 title = new H2("Fleet Management");
	   title.getStyle().set("margin", "0");

	// search box
	TextField searchField = FormInputs.text(new TextField(), 200);
			  searchField.setWidth("300px");
			  searchField.setPlaceholder("Search unit or plate number...");			
			  searchField.setPrefixComponent(VaadinIcon.SEARCH.create());
			  searchField.setClearButtonVisible(true);
			  searchField.setValueChangeMode(ValueChangeMode.LAZY);
			  searchField.addValueChangeListener(
					  	event -> {
					  		currentSearchFilter = normalizeSearchFilter(event.getValue());
					  		refreshGrid();
					  	}
			  );

	// add new bus
	Button addButton = new Button("Add Bus", event -> openCreateDialog());
		   addButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

	// align the search box, add bus, and refresh
	HorizontalLayout actions = new HorizontalLayout(
												searchField,
												addButton,
												new RefreshButton(this::refreshGrid)
	);
		        	 actions.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
	
	header.add(title, actions);
	return header;
    }

    // --- grid layout ---
    private void configureGrid() {
        grid.setSizeFull();
        // unit number
        grid.addColumn(FleetUnitSummaryView::unitNumber)
											        .setKey("unitNumber")
											        .setHeader("Unit Number")
											        .setSortable(true);
        //plate number
        grid.addColumn(FleetUnitSummaryView::plateNumber)
											        .setKey("plateNumber")
											        .setHeader("Plate Number")
											        .setSortable(true);
        // capacity
        grid.addColumn(FleetUnitSummaryView::capacity)
											        .setKey("capacity")
											        .setHeader("Capacity")
											        .setSortable(true);
        // fleet status OR status
        grid.addColumn(FleetUnitSummaryView::administrativeStatus)
											        .setKey("Status")
											        .setHeader("Status")
											        .setSortable(true);
        // availability
        grid.addColumn(FleetUnitSummaryView::availability).setHeader("Availability");

        // filter the grid using TextField searchField
        grid.setItemsPageable(pageable -> fleetService.searchUnits(
							                                new FleetUnitQuery(currentSearchFilter, null),
							                                pageable
							              ).getContent()
        );

        // actions column for - edit / status / archive
        grid.addComponentColumn(this::createActionButtons).setHeader("Actions");
        
        // when you double click the record showDetails
        grid.addItemDoubleClickListener(event -> showDetails(event.getItem()));
    }

    // --- Action buttons ---
    private HorizontalLayout createActionButtons(FleetUnitSummaryView unit) {

    	// edit
        Button editButton = new Button(
			                        "Edit",
			                        	event -> openEditDialog(unit.id())
        );
        
        // status
        Button statusButton = new Button(
			                        "Status",
			                        event -> openStatusDialog(
				                                        unit.id(),
				                                        unit.operationalStatus()
			                                 )
        );

        // action button layout
        HorizontalLayout actions = new HorizontalLayout(
							                        editButton,
							                        statusButton
        );

        // if the user is an admin, show archive button
        if (authenticationContext.hasRole(SYSTEM_ADMIN_ROLE)) {

        // archive
        Button archiveButton = new Button(
				                      "Archive",
				                     event -> openArchiveDialog(unit)
        );
        archiveButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        actions.add(archiveButton);
        }
        return actions;
    }
    
    // --- create fleet form ---
    private void openCreateDialog() {
    	Dialog dialog = Dialogs.create();
    		   dialog.setHeaderTitle("Register New Bus");

        TextField unitNumber = FormInputs.text(new TextField("Unit Number"), 30);
        TextField plateNumber = FormInputs.text(new TextField("Plate Number"), 20);
        IntegerField capacity = FormInputs.integer(new IntegerField("Capacity"), 1, 80);

        unitNumber.setRequiredIndicatorVisible(true);
		plateNumber.setRequiredIndicatorVisible(true);
		capacity.setRequiredIndicatorVisible(true);
										
		// set Capacity value RANGE: 1 to 80, INTEGER
		capacity.setMin(1);
		capacity.setMax(80);
		capacity.setValue(40); // add a pre-encoded 40 value text on the Capacity field

        FormLayout form = new FormLayout(
        		unitNumber,
        		plateNumber,
        		capacity
        );

        // save button
        Button saveButton = new Button("Save", event -> {
	    
        if (!FormInputs.validate(dialog)) {
	        return;
	    }

        Short value = getCapacity(capacity);
		
        if (value == null) {
        	return;
		}

        try {
        
        // if the bus fleet form successfully submitted
        fleetService.createUnit(
        						new CreateFleetUnitErrorCommand(
        													unitNumber.getValue(),
						                                    plateNumber.getValue(),
						                                    value
		));
        dialog.close();
        refreshGrid();
        	showSuccess("Bus fleet registered successfully.");

        // otherwise, show error message
        } catch (RuntimeException exception) {
        	showError("Register bus fleet", exception);
        }});
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        
        // cancel button
        Button cancelButton = new Button("Cancel",event -> dialog.close());

        dialog.getFooter().add(
        					cancelButton,
        					saveButton
        );
							
        dialog.add(form);
        dialog.open();
    }

    // --- edit fleet ---
    private void openEditDialog(Long unitId) {
    final FleetUnitView unit;

    // load the fleet unit
	try {
            unit = fleetService.getUnit(unitId);

	} catch (RuntimeException exception) {

			showError("Load fleet unit", exception);
		
	return;
	}

    Dialog dialog = Dialogs.create();
    	   dialog.setHeaderTitle("Edit Bus: " + unit.unitNumber());

    	// unit number 
        TextField unitNumber = FormInputs.text(new TextField("Unit Number"), 30);
        		  unitNumber.setValue(unit.unitNumber());
        		  
		// plate number									        
        TextField plateNumber = FormInputs.text(new TextField("Plate Number"), 20);
        		  plateNumber.setValue(unit.plateNumber());
        		  
        // capacity
        IntegerField capacity = FormInputs.integer(new IntegerField("Capacity"), 1, 80);
        			 capacity.setMin(1);
        			 capacity.setMax(80);
        			 capacity.setValue((int) unit.capacity());

    FormLayout form = new FormLayout(
    							unitNumber,
				                plateNumber,
				                capacity
    );

    // save edited fleet
    Button saveButton = new Button("Save", event -> {
        if (!FormInputs.validate(dialog)) {
        	return;
        }

        Short value = getCapacity(capacity);
			
        if (value == null) {
        	return;
        }
		
        // save successful
        try {
        fleetService.updateUnit(new UpdateFleetUnitErrorCommand(
        	unitId,
        	unitNumber.getValue(),
        	plateNumber.getValue(),
        	value
        ));
			
        dialog.close();
        refreshGrid();
        showSuccess("Bus updated successfully.");
			
        // save error
        } catch (RuntimeException exception) {
        showError("Update bus", exception);
        }});

        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        
    // cancel
    Button cancelButton = new Button("Cancel", event -> dialog.close());

        dialog.getFooter().add(
        					cancelButton,
        					saveButton
		);
		dialog.add(form);
		dialog.open();
    }

    // show details popup window
    // TODO, make this a grid list view 2 columns
    private void showDetails(FleetUnitSummaryView unit) {

        detailsDialog.removeAll();
        Dialogs.field(detailsDialog, "Record ID", unit.id());

        // unit number
        detailsDialog.add(
			                new Paragraph(
			                        "Unit Number: "
			                                + unit.unitNumber()
			                )
        );

        // plate number
        detailsDialog.add(
			                new Paragraph(
			                        "Plate Number: "
			                                + unit.plateNumber()
			                )
        );

        // capacity
        detailsDialog.add(
			                new Paragraph(
			                        "Capacity: "
			                                + unit.capacity()
			                )
        );

        // status
        detailsDialog.add(
			                new Paragraph(
			                        "CURRENT STATUS: "
                                + unit.administrativeStatus()
			                )
        );

        Dialogs.field(detailsDialog, "av:", unit.availability());
        detailsDialog.open();
    }

    // close the details popup window
    private void closeDetails() {
        detailsDialog.close();
    }


    // --- status dialog ---
    private void openStatusDialog(Long unitId, String currentStatus) {
    final FleetUnitView unit;
    
    try {
    	
    	unit = fleetService.getUnit(unitId);
    
    } catch (RuntimeException exception) {
    	
    	showError("Load fleet unit", exception);
            
    	return;
    }
    
    Dialog dialog = Dialogs.create();
           dialog.setHeaderTitle("Bus Status: " + unit.unitNumber());
           dialog.setWidth("560px");
    
    // fleet status dropdown
    ComboBox<String> administrativeStatus = FormInputs.choice(new ComboBox<>("Status"));
        administrativeStatus.setRequiredIndicatorVisible(true);
        administrativeStatus.setItems(
        						"ACTIVE",
        						"INACTIVE"
        );
        administrativeStatus.setValue(unit.administrativeStatus());
    
    // fleet availability dropdown
    ComboBox<String> availability = FormInputs.choice(new ComboBox<>("Availability"));
        availability.setRequiredIndicatorVisible(true);
        availability.setItems(
        				"AVAILABLE",
        				"MAINTENANCE",
        				"INSPECTION_HOLD",
        				"OUT_OF_SERVICE",
        				"UNKNOWN"
        );
        availability.setValue(unit.availability());
    
    // reason description
    TextArea reason = FormInputs.notes(new TextArea("Reason for Availability Change"));
        reason.setWidthFull();
        availability.addValueChangeListener(event -> {
            reason.setRequiredIndicatorVisible(!unit.availability().equals(event.getValue()));
            reason.setInvalid(false);
    });
    
    Button save = new Button("Save", event -> {
    if (!FormInputs.validate(dialog)) {
    	return;
    }
    
    // if change status & availability is success
    try {
    fleetService.updateState(new UpdateFleetStateCommand(
							    					unitId,
							                        administrativeStatus.getValue(),
							                        availability.getValue(),
							                        reason.getValue()));
	dialog.close();
	closeDetails();
	refreshGrid();
	showSuccess("Fleet status and availability saved.");
    
	// error
    } catch (RuntimeException exception) {
    showError("Update bus status", exception);
    }
    });
    
    // save / cancel buttons
    save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
    dialog.add(new VerticalLayout(
    						administrativeStatus,
    						availability,
    						reason));
    
    dialog.getFooter().add(
    		new Button("History", event -> openAvailabilityHistory(unitId)),
    		new Button("Cancel", event -> dialog.close()), save);
    
    dialog.open();
    }

    // --- check fleet record history ---
    private void openAvailabilityHistory(Long unitId) {
    
    Dialog dialog = Dialogs.create();
    	   dialog.setHeaderTitle("Vehicle Availability History");
    	   dialog.setWidth("1000px");
    
    // grid view of history
    Grid<VehicleAvailabilityHistoryView> history = DataGrids.create();
        history.addColumn(VehicleAvailabilityHistoryView::previousAvailability).setHeader("Previous");
        history.addColumn(VehicleAvailabilityHistoryView::availability).setHeader("Availability");
        history.addColumn(VehicleAvailabilityHistoryView::effectiveAt).setHeader("Effective Time");
        history.addColumn(VehicleAvailabilityHistoryView::recordedAt).setHeader("Recorded Time");
        history.addColumn(VehicleAvailabilityHistoryView::recordedBy).setHeader("Recorded By");
        history.addColumn(VehicleAvailabilityHistoryView::sourceType).setHeader("Source");
        history.addColumn(VehicleAvailabilityHistoryView::verificationStatus).setHeader("Verification");
        history.addColumn(VehicleAvailabilityHistoryView::reason).setHeader("Reason");
        history.setItemsPageable(pageable -> fleetService.availabilityHistory(unitId, pageable).getContent());
    
    dialog.add(history);
    
    // close history
    dialog.getFooter().add(
    			new Button("Close", event -> dialog.close()));
    dialog.open();
    }

    // --- archive fleet ---
    private void openArchiveDialog(FleetUnitSummaryView unit) {
    
    	ConfirmationDialog dialog = new ConfirmationDialog();

						   dialog.setHeader(
							             "Do you want to archive this fleet unit?"
						   );
							
						   dialog.setText(
								         "Archive unit "
								         + unit.unitNumber()
								         + "? It will be removed from "
								         + "the active fleet list."
						   );
							
	dialog.setCancelable(true);
	dialog.setConfirmText("Archive Unit");
	dialog.setConfirmButtonTheme("error primary");
							
    dialog.addConfirmListener(event -> {
	
    // archive success
    try {
	fleetService.archiveUnit(unit.id());
	refreshGrid();
	closeDetails();
	showSuccess("Fleet unit archived successfully.");
	
	// archive fail									
	} catch (RuntimeException exception) {
	showError("Archive fleet unit", exception);
	}
    });
    
	dialog.open();
    }
    
    // --- additional ---
    // refresh
    private void refreshGrid() {
    	grid.getDataProvider().refreshAll();
    }

    // check capacity limit
    private Short getCapacity(IntegerField field) {
    Integer value = field.getValue();

    // Capacity should not be negative value
	if (value == null || value < 1) {
	showError("Validate capacity",
			new CommandValidationException("Capacity must be greater than zero."));
	return null;
	}
	
	// Capacity should not exceed above 80
	if (value > 80) {
	showError("Validate capacity",
			new CommandValidationException("Capacity must not exceed 80 passengers."));
	return null;
	}
	
	return value.shortValue();
    }

    // filter search
    private static String normalizeSearchFilter(String value) {
    if (value == null) {
	return "";
	}
    
    return value.trim();
    }

    // --- additional feedback messages ---
    
    // success
    private void showSuccess(String message) {
    Notification.show(message).addThemeVariants(NotificationVariant.LUMO_SUCCESS);
    }

    // error
    private void showError(
			            String operation,
			            RuntimeException exception) {
        com.transit.arctransit.common.ui.ApplicationErrors.show(exception);
    }
    private void showErrorNotification(String message) {
    	
    Notification.show(message == null || message.isBlank()
						                                ? "The operation could not be completed."
						                                : message
               ).addThemeVariants(NotificationVariant.LUMO_ERROR);
    }
}
