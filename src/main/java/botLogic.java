
import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Update;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;


import java.util.function.Consumer;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;

public class botLogic {

	//to allow back and forth comunications
	private TelegramBot bot;

	//a map to process commands and turn them into function calls
	public Map< String, Consumer<Update> > executeTextCommands = new HashMap< String, Consumer<Update> >();

	//a map to register what userIds are allowed and simulteniously store names
	public Map<Long, String> usernames = new HashMap<Long, String>();

	//a map to keep a log of what user belongs to what chat
	public Map<Long, Long> userToChat = new HashMap<Long, Long>();

	//a map to avoid texting registered users that simply are not actively playing
	public Map<Long, Boolean> activeUsers = new HashMap<Long, Boolean>();

	//a map to quickly let a user register an help request
	public Map<Long, HelpRequest> helpedToHelpReq = new HashMap<Long, HelpRequest>();

	//a map to connect a helper to the helped user
	public Map<Long, Long> helperToHelped = new HashMap<Long, Long>();

	//a map that records what each user has recorded
	public Map<Long, Integer> userToDice =  new HashMap<Long, Integer>();

	//a queue that keeps track of who's available to become an helper
	public HelperQueue<Long> helpersQueue = new HelperQueue<Long>(activeUsers);


	botLogic(TelegramBot bot){

		this.bot = bot;

		//save allowed users
		usernames.put(0L, "Fede");
		activeUsers.put(0L, false);

		//map the proper commands
		executeTextCommands.put( "/start", (Update tmpUpdt) -> this.start(tmpUpdt) );
		executeTextCommands.put( "/end", (Update tmpUpdt) -> this.end(tmpUpdt) );
		executeTextCommands.put( "/ally", (Update tmpUpdt) -> this.ally(tmpUpdt) );
		executeTextCommands.put( "/help", (Update tmpUpdt) -> this.help(tmpUpdt) );

		
	};

	public String findCommand(Update update){

		Message incomingMessage = update.message();
		String incomingText = incomingMessage.text();

		//process only non-null text and non-null messages
		if ( (incomingMessage == null) || (incomingText == null)){return null;}

		String[] tmpCommand = incomingText.split("\\s+");

		//process only commands made by at least one word
		if ( !(tmpCommand.length >= 1) ){return null;}

		//if something is not a valid command refuse it outright
		if (!executeTextCommands.containsKey(tmpCommand[0])){return null;}

		return tmpCommand[0];
	}

	
	private void start(Update currUpdate){

		long userId = currUpdate.message().from().id();
		long chatId = currUpdate.message().chat().id();

		//mark the user as active
		activeUsers.put(userId, true);

		//correlate the user to its chat
		userToChat.put(userId, chatId);

		//now, it's definetely an available helper
		helpersQueue.addLast(userId);

		//send some confirmation messages
		SendMessage tmpMessage = new SendMessage(chatId, "bentornato, " + usernames.get(userId) + "!");
		this.bot.execute(tmpMessage);
	}

	private void end(Update currUpdate){

		long userId = currUpdate.message().from().id();
		long chatId = currUpdate.message().chat().id();

		//we mark the user as inactive, but we won't remove them from the Queue. That's slow! Instead, we will be time to chose
		//a new helper, we will use their activeness to determine whether they are the right pick!
		activeUsers.put(userId, false);

		//send some confirmation messages
		SendMessage tmpMessage = new SendMessage(chatId, "arrivederci, " + usernames.get(userId) + "!");
		this.bot.execute(tmpMessage);
	}

	private void ally(Update currUpdate){

		Message incomingMessage = currUpdate.message();

		long helpedId = incomingMessage.from().id();
		long chatId = incomingMessage.chat().id();

		if ( !activeUsers.get(helpedId) ){

			SendMessage tmpMessage = new SendMessage(chatId, "You need to /start before requesting allies!");
			this.bot.execute(tmpMessage);
			return;	
		}
		

		String incomingText = incomingMessage.text();
		String[] tokens = incomingText.split("\\s+");

		//make sure you manage any existing and still pending requests first!

		if ( helpedToHelpReq.get(helpedId) != null ){

			//get the current active HelpRequest we wish to override
			HelpRequest currHelpRequest = helpedToHelpReq.get(helpedId);

			//save the current helper's id
			long currHelperId = currHelpRequest.helperId;

			//nullify the helper duties
			helperToHelped.put(currHelperId, null);

			//re-add the helper id to the available helpers
			helpersQueue.addLast(currHelperId);			
		}


		try{

			//extract the dice rolls reported or if none were available input and empty string
			String diceRolls;
			if (tokens.length >= 2){diceRolls = tokens[1];}
			else{diceRolls = "";}

			//create an appropriate help request
			HelpRequest helpRequest = new HelpRequest();

			//parse it into an helpRequest
			helpRequest.parseStringIntoRolls(diceRolls);

			//get the helper id from the Queue
			long helperId = helpersQueue.removeFirst();
			
			helpRequest.setHelperId(helperId);

			//place the help request
			helpedToHelpReq.put(helpedId, helpRequest);

			//memorize what help will be later serving it
			helperToHelped.put(helperId, helpedId);

			SendMessage tmpMessage = new SendMessage(helperId, usernames.get(helpedId) + " requested your help! Use /help to comply!");
			this.bot.execute(tmpMessage);
		}
		catch (NoSuchElementException e){

			SendMessage tmpMessage = new SendMessage(chatId, "Shit! No helper is available!");
			this.bot.execute(tmpMessage);
			return;			
		}
		catch (NumberFormatException e){

			SendMessage tmpMessage = new SendMessage(chatId, "Parsing Error: the input wasn't a string of numbers!");
			this.bot.execute(tmpMessage);
			return;			
		}
		catch (InvalidRollException e){

			SendMessage tmpMessage = new SendMessage(chatId, "Parsing Error: some numbers are not valid dice values!");
			this.bot.execute(tmpMessage);
			return;
		}

	}

	private void help(Update currUpdate){

		Message incomingMessage = currUpdate.message();

		long helperId = incomingMessage.from().id();
		long chatId = incomingMessage.chat().id();

		if ( !activeUsers.get(helperId) ){

			SendMessage tmpMessage = new SendMessage(chatId, "You need to /start before helping anyone!");
			this.bot.execute(tmpMessage);
			return;	
		}		

		String incomingText = incomingMessage.text();
		String[] tokens = incomingText.split("\\s+");


		try{

			//extract the dice rolls reported or if none were available input and empty string
			String statement;
			if (tokens.length >= 2){statement = tokens[1];}
			else{
				SendMessage tmpMessage = new SendMessage(chatId, "Error: could not parse your input!");
				this.bot.execute(tmpMessage);
				return;
			}

			//get the assigned helped id
			long helpedId = helperToHelped.get(helperId);

			//get its associated help request
			HelpRequest helpRequest = helpedToHelpReq.get(helpedId);

			//import the string into statement
			helpRequest.parseStringIntoStatement(statement);

			//get the iterator on all the users
			Iterator<Long> usersIterator = userToDice.keySet().iterator();

			String probText = "";

			//run the probability computation for each active user

			while (usersIterator.hasNext()) {

				long nextUser = usersIterator.next();

				boolean isActive = activeUsers.get(nextUser);
				Integer totUserDice = userToDice.get(nextUser);

				double trueProb = 0.0;
				
				if ( (isActive) && (totUserDice != null) ){

					trueProb = helpRequest.computeTrueProb(totUserDice);

					probText += usernames.get(nextUser) + " true probabilty: " +
							    Double.toString(trueProb) + "\n";
				}				
			}

			long helpedChatId = userToChat.get(helpedId);

			//send the helped user the probabilities
			SendMessage tmpMessage = new SendMessage(helpedChatId, probText);
			this.bot.execute(tmpMessage);

			//now, that we helped them we need to:

			//nullify the help request we just solved
			helpedToHelpReq.put(helpedId, null);

			//disjoin the helper from the helpedId
			helperToHelped.put(helperId, null);

			//re-add the helper to the HelpersQueue
			helpersQueue.addLast(helperId);


		}
		catch (IOException e){

			SendMessage tmpMessage = new SendMessage(chatId, "Parsing Error: the numbers inputted were not enough!");
			this.bot.execute(tmpMessage);
			return;			
		}
		catch (NumberFormatException e){

			SendMessage tmpMessage = new SendMessage(chatId, "Parsing Error: the input wasn't a string of numbers!");
			this.bot.execute(tmpMessage);
			return;			
		}
		catch (InvalidRollException e){

			SendMessage tmpMessage = new SendMessage(chatId, "Parsing Error: some numbers are not valid dice values!");
			this.bot.execute(tmpMessage);
			return;
		}

	}


	
}
