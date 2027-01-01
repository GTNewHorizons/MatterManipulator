package com.recursive_pineapple.matter_manipulator.common.items.manipulator;

import static com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.LABEL_BACKGROUND;
import static com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.makeCoordinateRow;
import static com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.makeHeader;
import static com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.padding;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;

import com.gtnewhorizons.modularui.api.drawable.Text;
import com.gtnewhorizons.modularui.api.math.Color;
import com.gtnewhorizons.modularui.api.math.Pos2d;
import com.gtnewhorizons.modularui.api.screen.ModularWindow;
import com.gtnewhorizons.modularui.api.widget.Widget;
import com.gtnewhorizons.modularui.common.widget.Column;
import com.gtnewhorizons.modularui.common.widget.Row;
import com.gtnewhorizons.modularui.common.widget.TextWidget;
import com.gtnewhorizons.modularui.common.widget.VanillaButtonWidget;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.Coord;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.CoordComponent;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.SizeStorage;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.TransformWindow;
import com.recursive_pineapple.matter_manipulator.common.networking.Messages;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;

class ExclusionEditor {

    private final EntityPlayer player;
    // The editor's own copy. The server's reply to a click replaces the item, which would undo the clicks after it.
    private final List<Exclusion> exclusions;
    private int selectedIndex;
    private final List<SizeStorage> sizes = new ArrayList<>();

    private ExclusionEditor(EntityPlayer player, List<Exclusion> exclusions) {
        this.player = player;
        this.exclusions = exclusions;
    }

    static void open(TransformWindow transformWindow, List<Exclusion> exclusions) {
        ExclusionEditor editor = new ExclusionEditor(transformWindow.buildContext.getPlayer(), exclusions);

        transformWindow.buildContext.addCloseListener(() -> MMRenderer.selectedExclusion = null);
        transformWindow.buildDirectionWidget();
        editor.addWidgets(transformWindow.builder);
        transformWindow.open();
        editor.selectLookedAtExclusion();
    }

    private void addWidgets(ModularWindow.Builder builder) {
        Widget name = TextWidget.dynamicText(() -> new Text(getExclusionName()).shadow())
            .setSynced(false)
            .setDefaultColor(Color.WHITE.dark(1))
            .setBackground(LABEL_BACKGROUND)
            .setSize(90, 18);

        ArrayList<Widget> widgets = new ArrayList<>();
        addExclusionCoordinates(widgets, "mm.transform.header.coord_a", Coord.CopyA);
        addExclusionCoordinates(widgets, "mm.transform.header.coord_b", Coord.CopyB);
        addExclusionCoordinates(widgets, "mm.transform.header.move", Coord.Copy);
        Collections.addAll(
            widgets,
            new Row().widgets(
                makeStepButton("<", -1),
                padding(2, 2),
                name,
                padding(2, 2),
                makeStepButton(">", 1)
            ),
            padding(2, 2),
            new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.gui.remove_exclusion"))
                .setClickableGetter(() -> !exclusions.isEmpty())
                .setOnClick((clickData, button) -> removeSelectedExclusion())
                .setSynced(false, false)
                .setSize(130, 18)
        );

        Column column = new Column().widgets(widgets);

        column.setPosProvider((screenSize, window, parent) -> {
            int x = screenSize.width - column.getSize().width - 10;
            int y = (screenSize.height - column.getSize().height) / 2;

            return new Pos2d(x, y);
        });

        builder.widget(column);
    }

    private void selectLookedAtExclusion() {
        Vec3 eyes = MMUtils.getPosition(player, 1);
        Vec3 look = player.getLookVec();
        Vec3 farAway = eyes.addVector(look.xCoord * 1000, look.yCoord * 1000, look.zCoord * 1000);

        int lookedAt = Exclusion.findNearestOnLine(exclusions, eyes, farAway);
        int newest = exclusions.size() - 1;

        selectExclusion(lookedAt == -1 ? newest : lookedAt);
    }

    private Exclusion getSelectedExclusion() {
        return exclusions.get(selectedIndex);
    }

    private String getExclusionName() {
        return StatCollector.translateToLocalFormatted(
            getSelectedExclusion().include ? "mm.gui.selected_inclusion" : "mm.gui.selected_exclusion",
            selectedIndex + 1,
            exclusions.size()
        );
    }

    private Widget makeStepButton(String label, int step) {
        return new VanillaButtonWidget().setDisplayString(label)
            .setClickableGetter(() -> exclusions.size() > 1)
            .setOnClick((clickData, button) -> selectExclusion(Math.floorMod(selectedIndex + step, exclusions.size())))
            .setSynced(false, false)
            .setSize(18, 18);
    }

    private void selectExclusion(int index) {
        selectedIndex = index;
        MMRenderer.selectedExclusion = getSelectedExclusion();
        Messages.SelectExclusion.sendToServer(index);

        // measure the new area, even if Ctrl is still held
        for (SizeStorage size : sizes)
            size.present = false;
    }

    private void removeSelectedExclusion() {
        exclusions.remove(selectedIndex);
        saveExclusions();
        Messages.RemoveExclusion.sendToServer();

        if (exclusions.isEmpty()) {
            player.closeScreen();
        } else {
            selectExclusion(Math.min(selectedIndex, exclusions.size() - 1));
        }
    }

    private void saveExclusions() {
        ItemStack stack = player.getHeldItem();
        MMState state = ItemMatterManipulator.getState(stack);
        state.config.exclusions = exclusions;
        ItemMatterManipulator.setState(stack, state);
    }

    private void addExclusionCoordinates(List<Widget> widgets, String header, Coord coord) {
        widgets.add(makeHeader(StatCollector.translateToLocal(header)));

        for (CoordComponent component : CoordComponent.values()) {
            widgets.add(padding(2, 2));
            widgets.add(makeExclusionCoordinateEditor(coord, component));
        }

        widgets.add(padding(10, 2));
    }

    private Row makeExclusionCoordinateEditor(Coord coord, CoordComponent component) {
        IntSupplier getter = () -> switch (coord) {
            case CopyA -> component.get(getSelectedExclusion().a);
            case CopyB -> component.get(getSelectedExclusion().b);
            default -> 0;
        };

        IntConsumer setter = i -> {
            Exclusion exclusion = getSelectedExclusion();

            switch (coord) {
                case CopyA -> component.set(exclusion.a, i);
                case CopyB -> component.set(exclusion.b, i);
                case Copy -> {
                    component.set(exclusion.a, component.get(exclusion.a) + i);
                    component.set(exclusion.b, component.get(exclusion.b) + i);
                }
            }

            saveExclusions();
            Messages.SetExclusionA.sendToServer(exclusion.a);
            Messages.SetExclusionB.sendToServer(exclusion.b);
        };

        SizeStorage size = new SizeStorage(coord, component, () -> getSelectedExclusion().getBox());
        sizes.add(size);

        return makeCoordinateRow(coord, component, getter, setter, size);
    }
}
