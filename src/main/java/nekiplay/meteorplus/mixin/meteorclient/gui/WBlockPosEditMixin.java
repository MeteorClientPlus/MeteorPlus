package nekiplay.meteorplus.mixin.meteorclient.gui;

import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.input.WBlockPosEdit;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import nekiplay.meteorplus.mixinclasses.SpoofMode;
import nekiplay.meteorplus.settings.ConfigModifier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WBlockPosEdit.class, remap = false, priority = 1001)
public class WBlockPosEditMixin extends WHorizontalList {
	@Shadow
	public Runnable action;
	@Shadow
	public Runnable actionOnRelease;
	@Shadow
	private WTextBox textBoxX;
	@Shadow
	private WTextBox textBoxY;
	@Shadow
	private WTextBox textBoxZ;
	@Shadow
	private Screen previousScreen;
	@Shadow
	private BlockPos value;
	@Shadow
	private BlockPos lastValue;
	@Shadow
	private boolean clicking;

	@Inject(method = "addTextBox", at = @At("HEAD"), cancellable = true)
	private void addTextBox(CallbackInfo ci) {
		boolean spoofFake = isFakeSpoof();
		int displayX = this.value.getX() + (spoofFake ? ConfigModifier.get().x_spoof.get() : 0);
		int displayZ = this.value.getZ() + (spoofFake ? ConfigModifier.get().z_spoof.get() : 0);

		this.textBoxX = this.add(this.theme.textBox(Integer.toString(displayX), this::filterFixed)).minWidth(75.0).widget();
		this.textBoxY = this.add(this.theme.textBox(Integer.toString(this.value.getY()), this::filterFixed)).minWidth(75.0).widget();
		this.textBoxZ = this.add(this.theme.textBox(Integer.toString(displayZ), this::filterFixed)).minWidth(75.0).widget();
		this.textBoxX.actionOnUnfocused = () -> {
			try {
				this.lastValue = this.value;
				if (this.textBoxX.get().isEmpty()) {
					this.set(new BlockPos(0, 0, 0));
				} else {
					int offset = isFakeSpoof() ? ConfigModifier.get().x_spoof.get() : 0;
					this.set(new BlockPos(Integer.parseInt(this.textBoxX.get()) - offset, this.value.getY(), this.value.getZ()));
				}

				this.newValueCheck();
			} catch (NumberFormatException ignore) {
			}
		};
		this.textBoxY.actionOnUnfocused = () -> {
			try {
				this.lastValue = this.value;
				if (this.textBoxY.get().isEmpty()) {
					this.set(new BlockPos(0, 0, 0));
				} else {
					this.set(new BlockPos(this.value.getX(), Integer.parseInt(this.textBoxY.get()), this.value.getZ()));
				}

				this.newValueCheck();
			} catch (NumberFormatException ignore) {
			}
		};
		this.textBoxZ.actionOnUnfocused = () -> {
			try {
				this.lastValue = this.value;
				if (this.textBoxZ.get().isEmpty()) {
					this.set(new BlockPos(0, 0, 0));
				} else {
					int offset = isFakeSpoof() ? ConfigModifier.get().z_spoof.get() : 0;
					this.set(new BlockPos(this.value.getX(), this.value.getY(), Integer.parseInt(this.textBoxZ.get()) - offset));
				}

				this.newValueCheck();
			} catch (NumberFormatException ignore) {
			}
		};

		if (isSensorSpoof()) {
			textBoxX.set("***");
			updateRender(textBoxX);
			textBoxY.set("***");
			updateRender(textBoxY);
			textBoxZ.set("***");
			updateRender(textBoxZ);
		}
		ci.cancel();
	}

	@Unique
	private boolean isFakeSpoof() {
		return ConfigModifier.get().positionProtection.get() && ConfigModifier.get().spoofMode.get() == SpoofMode.Fake;
	}

	@Unique
	private boolean isSensorSpoof() {
		return ConfigModifier.get().positionProtection.get() && ConfigModifier.get().spoofMode.get() == SpoofMode.Sensor;
	}

	@Unique
	private void updateRender(WTextBox textBox) {
		textBox.setFocused(true);
		textBox.setFocused(false);
	}

	@Unique
	private boolean filterFixed(String text, char c) {
		boolean validate = true;
		boolean good;
		if ((c == '-' && text.isEmpty()) || text.equals("***")) {
			good = true;
			validate = false;
		} else {
			good = Character.isDigit(c);
		}

		if (good && validate) {
			try {
				Integer.parseInt(text + c);
			} catch (NumberFormatException var6) {
				good = false;
			}
		}
		return good;
	}

	@Shadow
	public BlockPos get() {
		return this.value;
	}

	@Shadow
	public void set(BlockPos value) {
		this.value = value;
	}

	@Shadow
	private void newValueCheck() {
		if (this.value != this.lastValue) {
			if (this.action != null) {
				this.action.run();
			}

			if (this.actionOnRelease != null) {
				this.actionOnRelease.run();
			}
		}

	}

}
