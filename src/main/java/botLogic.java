
import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Update;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;


import java.util.function.Consumer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;

public class botLogic {

	//to allow back and forth comunications
	private TelegramBot bot;

	//file.tsv containing userIds \t usernames
	private String userPath = "./users.tsv";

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

		try{
			this.usernames = botLogic.loadUsers(this.userPath);
		}
		catch(IOException e){
			System.out.println("Parsing Error: the user path couldn't be handled!");
		}

		//put every allowed userId on false

		for (long userId : this.usernames.keySet()){
			activeUsers.put(userId, false);
		}

		//map the proper commands
		executeTextCommands.put( "/start", (Update tmpUpdt) -> this.start(tmpUpdt) );
		executeTextCommands.put( "/end", (Update tmpUpdt) -> this.end(tmpUpdt) );
		executeTextCommands.put( "/ally", (Update tmpUpdt) -> this.ally(tmpUpdt) );
		executeTextCommands.put( "/help", (Update tmpUpdt) -> this.help(tmpUpdt) );
		executeTextCommands.put( "/dice", (Update tmpUpdt) -> this.dice(tmpUpdt) );
		executeTextCommands.put( "/me", (Update tmpUpdt) -> this.me(tmpUpdt) );

		
	};

	public static Map<Long, String> loadUsers(String filePath) throws IOException {

		Map<Long, String> users = new HashMap<>();

		for (String line : Files.readAllLines(Path.of(filePath))) {
			String[] fields = line.split("\t");

			if (fields.length != 2) {
				continue;
			}

			long userId = Long.parseLong(fields[0].trim());
			String username = fields[1].trim();

			users.put(userId, username);
		}

		return users;
	}



	public String findCommand(Update update){

		Message incomingMessage = update.message();

		if (incomingMessage == null){return null;}

		String incomingText = incomingMessage.text();

		//process only non-null text and non-null messages
		if ( incomingText == null){return null;}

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

		if (activeUsers.get(userId)){
			
			SendMessage tmpMessage = new SendMessage(chatId, "A Dubito game is already active! Use /end to close it!");
			this.bot.execute(tmpMessage);
			return;
		}

		//mark the user as active
		activeUsers.put(userId, true);

		//correlate the user to its chat
		userToChat.put(userId, chatId);

		//initially, no dice are set
		userToDice.put(userId, 0);

		//now, it could be a new helper, or it could be someone that just /end and /start
		//to avoid inserting duplicates we must check if that element is already present
		//in the HelpersQueue
		if (!helpersQueue.contains(userId)){helpersQueue.addLast(userId);}
		

		//send some confirmation messages
		SendMessage tmpMessage = new SendMessage(chatId, "bentornato, " + usernames.get(userId) + "!");
		this.bot.execute(tmpMessage);
	}

	private void end(Update currUpdate){

		long userId = currUpdate.message().from().id();
		long chatId = currUpdate.message().chat().id();

		//we mark the user as inactive, but we won't remove them from the Queue. That's slow! Instead, whene it will be time to chose
		//a new helper, we will use their activeness to determine whether they are the right pick!
		activeUsers.put(userId, false);

		//also, we must cleanup their HelpRequests!

		if (helperToHelped.get(userId) != null){

			long helpedId = helperToHelped.get(userId);
			long helpedChat = userToChat.get(helpedId);

			//nullify the previous help request
			helpedToHelpReq.put(helpedId, null);

			//remove the helper's link to the helped
			helperToHelped.put(userId, null);

			//notify the helped
			SendMessage tmpMessage = new SendMessage(helpedChat, "your previous helper has just quit! Ask for another /ally !");
			this.bot.execute(tmpMessage);
		}

		if (helpedToHelpReq.get(userId) != null){

			HelpRequest currHelpRequest = helpedToHelpReq.get(userId);

			long helperId = currHelpRequest.helperId;
			long helperChat = userToChat.get(helperId);

			//nullify the current help request
			helpedToHelpReq.put(userId, null);

			//remove the helper's link to the helped
			helperToHelped.put(helperId, null);

			//put the helper back in the queue!
			helpersQueue.addLast(helperId);

			//notify the helper
			SendMessage tmpMessage = new SendMessage(helperChat, "Your help is no longer needed! Your ally has just quit!");
			this.bot.execute(tmpMessage);
		}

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

			//remove the current request, so that even if the next parsing fails, we are still coherent
			helpedToHelpReq.put(helpedId, null);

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

			int maxIters = helpersQueue.size();
			boolean foundHelper = false;
			int k = 0;

			long helperId = 0L;

			while ( !(foundHelper) && (k < maxIters) ){

				//get the helper id from the Queue
				helperId = helpersQueue.removeFirst();

				if (helpedId != helperId){foundHelper = true;}
				else{helpersQueue.addLast(helperId); k += 1;}

			}

			if (!foundHelper){
				//If no-one else is available, you become your own helper
				helperId = helpedId;
            }
			
			//set the helper
			helpRequest.setHelperId(helperId);

			//the helper's chatId
			long helperChat = userToChat.get(helperId);

			//place the help request
			helpedToHelpReq.put(helpedId, helpRequest);

			//memorize what help will be later serving it
			helperToHelped.put(helperId, helpedId);

			SendMessage tmpMessage = new SendMessage(helperChat, usernames.get(helpedId) + " requested your help! Use /help to comply!");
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
			Long helpedId = helperToHelped.get(helperId);

			if (helpedId == null) {
    			SendMessage tmpMessage = new SendMessage(chatId, "Error: there is no one to help!");
				this.bot.execute(tmpMessage);
    			return;
			}

			//get its associated help request
			HelpRequest helpRequest = helpedToHelpReq.get(helpedId);

			if (helpRequest == null) {
				SendMessage tmpMessage = new SendMessage(chatId, "Shit! You have someone to help, but there is no request!");
				this.bot.execute(tmpMessage);
				return;
			}

			//import the string into statement
			helpRequest.parseStringIntoStatement(statement);

			//get the iterator on all the users
			Iterator<Long> usersIterator = activeUsers.keySet().iterator();

			String probTextGreater = "";
			String probTextEqual = "";

			//run the probability computation for each active user

			while (usersIterator.hasNext()) {

				long nextUser = usersIterator.next();

				boolean isActive = activeUsers.get(nextUser);
				Integer totUserDice = userToDice.get(nextUser);
				
				if ( (isActive) && (totUserDice != null) ){

					long[] probsOneJolly = helpRequest.computeTrueProbs(totUserDice, true);
					long[] probsNoJolly = helpRequest.computeTrueProbs(totUserDice, false);

					probTextGreater += usernames.get(nextUser)
								+ "\t> " + Long.toString(probsOneJolly[0]) + "\t\tJ1"
								+ "\t\t\t\t> " + Long.toString(probsNoJolly[0]) + "\t\tJ0"
								+ "\n";
					
					probTextEqual += usernames.get(nextUser)
								+ "\t= " + Long.toString(probsOneJolly[1]) + "\t\tJ1"
								+ "\t\t\t\t= " + Long.toString(probsNoJolly[1]) + "\t\tJ0"
								+ "\n";
				
				}				
			}

			long helpedChatId = userToChat.get(helpedId);

			//send the helped user the probabilities
			SendMessage tmpMessage = new SendMessage(helpedChatId, probTextGreater);
			this.bot.execute(tmpMessage);

			tmpMessage = new SendMessage(helpedChatId, probTextEqual);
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

	private void dice(Update currUpdate){

		long userId = currUpdate.message().from().id();
		long chatId = currUpdate.message().chat().id();

		if ( !activeUsers.get(userId) ){

			SendMessage tmpMessage = new SendMessage(chatId, "You need to /start before setting the dice amount");
			this.bot.execute(tmpMessage);
			return;	
		}	

		Message incomingMessage = currUpdate.message();
		String incomingText = incomingMessage.text();

		String[] tokens = incomingText.split("\\s+");

		if (tokens.length < 2){
			SendMessage tmpMessage = new SendMessage(chatId, "Parse Error: not enough arguments!");
			this.bot.execute(tmpMessage);
			return;
		}

		Integer currentDice = userToDice.get(userId);
		String argument = tokens[1];

		int newDice;

		switch (argument.toLowerCase()) {

			case "p" -> {
				if (currentDice == null){
					SendMessage tmpMessage = new SendMessage(chatId, "Shit! The dice count is non existent!");
					this.bot.execute(tmpMessage);
					return;
				}
				newDice = currentDice + 1;
			}

			case "m" -> {
				if (currentDice == null || currentDice == 0){
					SendMessage tmpMessage = new SendMessage(chatId, "Parse Error: the dice count cannot be further reduced!");
					this.bot.execute(tmpMessage);
					return;
				}
				newDice = currentDice - 1;
			}

			default -> {
				try {
					newDice = Integer.parseInt(argument);
				}
				catch (NumberFormatException e) {
					
					SendMessage tmpMessage = new SendMessage(chatId, "Parse Error: the number you inputted is not in the right format!");
					this.bot.execute(tmpMessage);
					return;
				}
			}
		}

		if (newDice < 0){
			SendMessage tmpMessage = new SendMessage(chatId, "Parse Error: you inputted a negative dice amount!");
			this.bot.execute(tmpMessage);
			return;
		}

		userToDice.put(userId, newDice);

		//once the dice was put, we just notify the user

		SendMessage tmpMessage = new SendMessage( chatId, "current dice amount: " + Integer.toString(newDice) );
		this.bot.execute(tmpMessage);
	}

	private void me(Update currUpdate){

		Message incomingMessage = currUpdate.message();

		long userId = incomingMessage.from().id();
		long chatId = incomingMessage.chat().id();

		if ( !activeUsers.get(userId) ){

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

			//get its associated help request
			HelpRequest helpRequest = helpedToHelpReq.get(userId);

			if (helpRequest == null) {
				SendMessage tmpMessage = new SendMessage(chatId, "Error: You have no help requestes active!");
				this.bot.execute(tmpMessage);
				return;
			}

			//and now, help yourself!

			//import the string into statement
			helpRequest.parseStringIntoStatement(statement);

			//get the iterator on all the users
			Iterator<Long> usersIterator = activeUsers.keySet().iterator();

			String probTextGreater = "";
			String probTextEqual = "";

			//run the probability computation for each active user

			while (usersIterator.hasNext()) {

				long nextUser = usersIterator.next();

				boolean isActive = activeUsers.get(nextUser);
				Integer totUserDice = userToDice.get(nextUser);
				
				if ( (isActive) && (totUserDice != null) ){

					long[] probsOneJolly = helpRequest.computeTrueProbs(totUserDice, true);
					long[] probsNoJolly = helpRequest.computeTrueProbs(totUserDice, false);

					probTextGreater += usernames.get(nextUser)
								+ "\t> " + Long.toString(probsOneJolly[0]) + "\t\tJ1"
								+ "\t\t\t\t> " + Long.toString(probsNoJolly[0]) + "\t\tJ0"
								+ "\n";
					
					probTextEqual += usernames.get(nextUser)
								+ "\t= " + Long.toString(probsOneJolly[1]) + "\t\tJ1"
								+ "\t\t\t\t= " + Long.toString(probsNoJolly[1]) + "\t\tJ0"
								+ "\n";
				
				}				
			}

			//send the helped user the probabilities
			SendMessage probsMessage = new SendMessage(chatId, probTextGreater);
			this.bot.execute(probsMessage);

			probsMessage = new SendMessage(chatId, probTextEqual);
			this.bot.execute(probsMessage);

			//now, that we helped them we need to:

			//get the assigned helper id
			long helperId = helpRequest.helperId;

			if (helperId == 0L) {
    			SendMessage tmpMessage = new SendMessage(chatId, "Shit! No helper was assigned to your request");
				this.bot.execute(tmpMessage);
    			return;
			}
			

			//nullify the help request we just solved
			helpedToHelpReq.put(userId, null);

			//disjoin the helper from the helpedId
			helperToHelped.put(helperId, null);

			//re-add the helper to the HelpersQueue
			helpersQueue.addLast(helperId);

			long helperChatId = userToChat.get(helperId);

			SendMessage returnMessage = new SendMessage(helperChatId, "Your help is no longer needed!");
			this.bot.execute(returnMessage);
    			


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
