
import com.pengrad.telegrambot.TelegramBot;

import com.pengrad.telegrambot.model.request.InlineKeyboardMarkup;
import com.pengrad.telegrambot.model.request.InlineKeyboardButton;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public class dubitoBot{

	private static String apiPath = System.getProperty("user.home") + "/Desktop/DubitoBotKey";

	public dubitoBot(){};

	public static String readApiKey(String filePath) throws IOException {
		return Files.readString(Path.of(filePath)).trim();
	}

	public static void main(String[] args){

		try{
			String apiKey = readApiKey(apiPath);

			InlineKeyboardMarkup diceKeyboard = new InlineKeyboardMarkup(
				new InlineKeyboardButton("➕").callbackData("plusDice"),
				new InlineKeyboardButton("➖").callbackData("minusDice")
			);

			TelegramBot botObj = new TelegramBot(apiKey);
			updatesProcessor upProcessor = new updatesProcessor(botObj);

			botObj.setUpdatesListener(upProcessor);
		}
		catch (IOException e){
			System.out.println("Error: the system could not retrieve the API key!");
		}

		



	}
	
}
