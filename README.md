# TODO

A personal Android to-do app with a square 2×2 home screen widget. Your tasks and their order are stored on the device. The app works offline without an account.

## Technology

The app uses Kotlin and Jetpack Compose for the interface, Room for local storage, and Jetpack Glance for the widget. The app and widget share the Room database. The widget updates when tasks or the theme change.

## Usage

| Action | In the app | On the widget |
| --- | --- | --- |
| Add a task | Tap **+** and type at the bottom of the list. Tap **Done** or tap outside the field to save. | Tap **+** to open the new task field in the app. |
| Rename a task | Tap its title | Tap its title to open the app. |
| Complete or reopen a task | Tap the circle to the left of its title. | Tap the circle to the left of its title. |
| Reorder tasks | Drag the six-dot handle on the right. | Tasks follow the order saved in the app. |
| Delete a task | Swipe left on the row, then tap the trash button. | Open the app to delete a task. |

Completed tasks stay in place, with dimmed, crossed-out titles. The widget shows up to **five tasks**, depending on the available space. **+N more** indicates how many additional tasks are in the list.

The **Theme** menu offers **System**, **Light**, and **Dark**. The app and widget share the same setting.

## Preview

![Four TODO screenshots showing the task list, completed tasks, the delete action, and the home screen widget](docs/screenshots/preview.png)
