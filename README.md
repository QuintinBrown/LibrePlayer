# LibrePlayer
Gapless FOSS music player written in Java.  
Runs on both Windows and Linux.  
Can scan a specified folder then extract album and track metadata then add the metadata to a sqlite database.  
Runs only in portable mode at the moment.  
Capable of playing mp3, flac, wav, ogg, opus, m4a, aac, and alac files.


<!-- GETTING STARTED -->
## Getting Started

### Installation
1. Download the latest compressed file in the releases section (rar for Windows, tar for Linux).  
2. Extract to the drive or folder of your choice.
3. Run the executable (LibrePlayer.exe for Windows, bin/LibrePlayer for Linux).
4. Click the cogwheel in the top right to import a folder containing your music, you can specify multiple folders by doing this another time.  


**Sub-folders should contain no other folders inside them, i.e. scanning the Music folder in `Music/Artist - Album` works, but `Music/Artist/Album` doesn't. In this scenario, you would need to scan the Artist folders individually.**  

<!-- THEMING -->
## Theming  

Multiple themes including a repo are in progress.  
Themes are made via html, css, and js files and are displayed via JavaFX WebView.  
Documentation for the APIs that themes interact with can be found [here](https://github.com/QuintinBrown/LibrePlayer/blob/main/docs/documentation-for-themes.md).  
This is the present default theme. The default theme will update features based on release features.  
The next release will contain multiple themes as well as the ability to change between theme.  
This is the current default theme:  
<img width="1230" height="770" alt="image" src="https://github.com/user-attachments/assets/106b3560-0169-4853-9341-aca215686da7" />





<!-- LICENSE -->
## License

Distributed under the GPL-3.0 license.
